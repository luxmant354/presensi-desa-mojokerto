package id.mjkkab.presensidesa

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.webkit.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * APK Global Presensi Perangkat Desa & Layanan Mandiri Warga — Kabupaten Mojokerto.
 * 1 file APK berlaku untuk seluruh desa se-Mojokerto:
 *  - Otomatis memuat daftar desa dari https://hub.teguhcomputer.com/api.php?action=villages
 *  - Perangkat cukup cari & klik nama desa (tanpa perlu hafal domain!)
 *  - Mendukung GPS Native Android + Kamera Selfie Depan Native + Mode Layanan Mandiri Warga.
 */
class MainActivity : AppCompatActivity() {

    private val hubVillagesUrl = "https://hub.teguhcomputer.com/api.php?action=villages"

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var tvDomainTitle: TextView

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraImageUri: Uri? = null

    private val prefs by lazy { getSharedPreferences("presensi_desa_prefs", MODE_PRIVATE) }

    data class VillageItem(
        val namaDesa: String,
        val kecamatan: String,
        val domain: String,
        val hasAbsensi: Boolean
    ) {
        override fun toString(): String {
            val kec = if (kecamatan.isNotBlank()) "Kec. $kecamatan" else ""
            return "Desa $namaDesa" + (if (kec.isNotBlank()) " — $kec" else "") + "\n$domain"
        }
    }

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = filePathCallback
        filePathCallback = null
        if (cb == null) return@registerForActivityResult

        if (result.resultCode == Activity.RESULT_OK) {
            val dataUri = result.data?.data
            if (dataUri != null) {
                cb.onReceiveValue(arrayOf(dataUri))
            } else if (cameraImageUri != null) {
                cb.onReceiveValue(arrayOf(cameraImageUri!!))
            } else {
                cb.onReceiveValue(null)
            }
        } else {
            cb.onReceiveValue(null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        tvDomainTitle = findViewById(R.id.tvDomainTitle)

        requestRuntimePermissions()
        setupWebView()

        findViewById<Button>(R.id.btnSwitchDesa).setOnClickListener {
            showVillageSelectorDialog(allowCancel = true)
        }

        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }

        val savedDomain = prefs.getString("desa_domain", "") ?: ""
        val savedName = prefs.getString("desa_name", "") ?: ""
        val savedMode = prefs.getString("app_mode", "presensi") ?: "presensi"
        if (savedDomain.isBlank()) {
            showVillageSelectorDialog(allowCancel = false)
        } else {
            loadVillageUrl(savedDomain, savedName, savedMode)
        }
    }

    private fun requestRuntimePermissions() {
        val perms = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.CAMERA
        )
        val needed = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), 1001)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.setGeolocationEnabled(true)
        s.allowFileAccess = true
        s.allowContentAccess = true
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                swipeRefresh.isRefreshing = false
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return false
                if (u.startsWith("http://") || u.startsWith("https://")) {
                    return false
                }
                return try {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
                    true
                } catch (_: Exception) {
                    false
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                callback?.invoke(origin, true, false)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback

                val isCapture = fileChooserParams?.isCaptureEnabled == true
                val photoFile = File(cacheDir, "selfie_${System.currentTimeMillis()}.jpg")
                cameraImageUri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "${applicationContext.packageName}.fileprovider",
                    photoFile
                )

                val cameraIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
                    putExtra(MediaStore.EXTRA_OUTPUT, cameraImageUri)
                    putExtra("android.intent.extras.CAMERA_FACING", 1)
                    putExtra("android.intent.extras.LENS_FACING_FRONT", 1)
                    putExtra("android.intent.extra.USE_FRONT_CAMERA", true)
                    addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                if (isCapture) {
                    fileChooserLauncher.launch(cameraIntent)
                    return true
                }

                val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                val chooser = Intent(Intent.ACTION_CHOOSER).apply {
                    putExtra(Intent.EXTRA_INTENT, contentIntent)
                    putExtra(Intent.EXTRA_TITLE, "Pilih Kamera atau Foto Bukti")
                    putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cameraIntent))
                }
                fileChooserLauncher.launch(chooser)
                return true
            }
        }
    }

    private fun showVillageSelectorDialog(allowCancel: Boolean) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }

        val rg = RadioGroup(this).apply {
            orientation = RadioGroup.HORIZONTAL
            setPadding(0, 0, 0, 12)
        }
        val rbPresensi = RadioButton(this).apply {
            id = 1
            text = "Presensi Perangkat"
            isChecked = (prefs.getString("app_mode", "presensi") != "warga")
        }
        val rbWarga = RadioButton(this).apply {
            id = 2
            text = "Layanan Warga"
            isChecked = (prefs.getString("app_mode", "presensi") == "warga")
        }
        rg.addView(rbPresensi)
        rg.addView(rbWarga)

        val etSearch = EditText(this).apply {
            hint = "Cari nama desa / kecamatan atau ketik domain..."
            isSingleLine = true
        }

        val tvStatus = TextView(this).apply {
            text = "Memuat daftar desa se-Mojokerto dari MjkHub..."
            textSize = 12f
            setPadding(0, 8, 0, 8)
        }

        val listView = ListView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                560
            )
        }

        layout.addView(rg)
        layout.addView(etSearch)
        layout.addView(tvStatus)
        layout.addView(listView)

        val allVillages = mutableListOf<VillageItem>()
        val filtered = mutableListOf<VillageItem>()
        val adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, filtered)
        listView.adapter = adapter

        fun applyFilter(q: String) {
            val kw = q.trim().lowercase()
            filtered.clear()
            for (v in allVillages) {
                if (kw.isEmpty() || v.namaDesa.lowercase().contains(kw) || v.kecamatan.lowercase().contains(kw) || v.domain.lowercase().contains(kw)) {
                    filtered.add(v)
                }
            }
            adapter.notifyDataSetChanged()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyFilter(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        val builder = AlertDialog.Builder(this)
            .setTitle("Pilih Desa — Kab. Mojokerto")
            .setView(layout)
            .setCancelable(allowCancel)
            .setPositiveButton("Buka Domain Manual") { _, _ ->
                var dom = etSearch.text.toString().trim().lowercase()
                dom = dom.removePrefix("https://").removePrefix("http://").trimEnd('/')
                if (dom.isBlank() || !dom.contains(".")) {
                    Toast.makeText(this, "Pilih salah satu desa di daftar atau ketik domain lengkap (mis. kesemen.mjkkab.id).", Toast.LENGTH_LONG).show()
                    showVillageSelectorDialog(allowCancel)
                    return@setPositiveButton
                }
                val mode = if (rg.checkedRadioButtonId == 2) "warga" else "presensi"
                saveAndOpen(dom, dom, mode)
            }
        if (allowCancel) {
            builder.setNegativeButton("Batal", null)
        }
        val dlg = builder.create()

        listView.setOnItemClickListener { _, _, position, _ ->
            val v = filtered.getOrNull(position) ?: return@setOnItemClickListener
            val mode = if (rg.checkedRadioButtonId == 2) "warga" else "presensi"
            dlg.dismiss()
            saveAndOpen(v.domain, "Desa ${v.namaDesa}", mode)
        }

        dlg.show()

        // Ambil daftar desa otomatis dari https://hub.teguhcomputer.com/api.php?action=villages
        thread {
            try {
                val conn = URL(hubVillagesUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                val arr = json.optJSONArray("villages")
                val loaded = mutableListOf<VillageItem>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        loaded.add(
                            VillageItem(
                                namaDesa = o.optString("nama_desa", ""),
                                kecamatan = o.optString("kecamatan", ""),
                                domain = o.optString("domain", ""),
                                hasAbsensi = o.optBoolean("has_absensi", false)
                            )
                        )
                    }
                }
                runOnUiThread {
                    allVillages.clear()
                    allVillages.addAll(loaded)
                    applyFilter(etSearch.text.toString())
                    tvStatus.text = if (loaded.isNotEmpty()) {
                        "Pilih desa Anda di bawah (${loaded.size} desa aktif di Mojokerto):"
                    } else {
                        "Belum ada desa di daftar Hub. Ketik domain desa lalu klik 'Buka Domain Manual'."
                    }
                }
            } catch (_: Exception) {
                runOnUiThread {
                    tvStatus.text = "Gagal memuat daftar otomatis. Ketik domain desa (mis. kesemen.mjkkab.id) lalu klik 'Buka Domain Manual'."
                }
            }
        }
    }

    private fun saveAndOpen(domain: String, displayName: String, mode: String) {
        prefs.edit()
            .putString("desa_domain", domain)
            .putString("desa_name", displayName)
            .putString("app_mode", mode)
            .apply()
        loadVillageUrl(domain, displayName, mode)
    }

    private fun loadVillageUrl(domain: String, displayName: String, mode: String) {
        val label = if (displayName.isNotBlank()) displayName else domain
        val path = if (mode == "warga") "/layanan-mandiri" else "/absensi_app"
        tvDomainTitle.text = if (mode == "warga") "Warga • $label" else "Presensi • $label"
        webView.loadUrl("https://$domain$path")
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }
}
