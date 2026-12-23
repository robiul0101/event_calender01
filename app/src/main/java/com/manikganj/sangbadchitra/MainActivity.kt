
package com.manikganj.sangbadchitra

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.util.Base64
import android.view.View
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var offlineView: LinearLayout

    private var fileChooserCallback:
        android.webkit.ValueCallback<Array<Uri>>? = null

    private val startUrl =
        "https://script.google.com/macros/s/AKfycbx10qxP0XUh3Yke0J2pU2mmDeHxSpeC4UbhluBQv6OJeOeeDXTZDrGEjOkrD_QzdhDq/exec"

    private val filePicker = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->

        val callback = fileChooserCallback
        fileChooserCallback = null

        if (callback != null) {
            val data = result.data

            val results =
                if (result.resultCode == RESULT_OK && data != null) {
                    WebChromeClient.FileChooserParams.parseResult(
                        result.resultCode,
                        data
                    )
                } else null

            callback.onReceiveValue(results)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFFFFFFFF.toInt())
        }

        progress = ProgressBar(
            this,
            null,
            android.R.attr.progressBarStyleHorizontal
        ).apply {
            max = 100
            visibility = View.GONE
        }

        webView = WebView(this).apply {

            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true

            settings.mixedContentMode =
                WebSettings.MIXED_CONTENT_NEVER_ALLOW

            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.setSupportMultipleWindows(true)

            settings.allowFileAccess = false
            settings.allowContentAccess = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT

            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance()
                .setAcceptThirdPartyCookies(this, true)

            // Existing text share bridge
            addJavascriptInterface(AppBridge(), "AndroidApp")

            // NEW: Native PDF share bridge
            addJavascriptInterface(
                PdfShareBridge(),
                "AndroidPdfShare"
            )
        }

        offlineView = createOfflineView()

        webView.webChromeClient = object : WebChromeClient() {

            override fun onProgressChanged(
                view: WebView?,
                newProgress: Int
            ) {
                progress.progress = newProgress

                progress.visibility =
                    if (newProgress in 1..99) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {

                val message = resultMsg ?: return false

                val popupWebView = WebView(this@MainActivity).apply {

                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.javaScriptCanOpenWindowsAutomatically = true
                    settings.setSupportMultipleWindows(false)

                    webViewClient = object : WebViewClient() {

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val uri = request?.url ?: return false
                            return handlePopupUrl(uri)
                        }

                        @Suppress("DEPRECATION")
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            url: String?
                        ): Boolean {
                            if (url.isNullOrBlank()) return false
                            return handlePopupUrl(Uri.parse(url))
                        }
                    }
                }

                val transport =
                    message.obj as? WebView.WebViewTransport
                        ?: run {
                            popupWebView.destroy()
                            return false
                        }

                transport.webView = popupWebView
                message.sendToTarget()

                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback:
                    android.webkit.ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {

                fileChooserCallback?.onReceiveValue(null)
                fileChooserCallback = filePathCallback

                return try {
                    val intent =
                        fileChooserParams?.createIntent()
                            ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                type = "*/*"
                                addCategory(Intent.CATEGORY_OPENABLE)
                            }

                    filePicker.launch(intent)
                    true

                } catch (e: Exception) {
                    fileChooserCallback = null
                    filePathCallback?.onReceiveValue(null)

                    Toast.makeText(
                        this@MainActivity,
                        "ফাইল নির্বাচন করা যাচ্ছে না",
                        Toast.LENGTH_SHORT
                    ).show()

                    false
                }
            }
        }

        webView.webViewClient = object : WebViewClient() {

            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                return handleMainUrl(request.url)
            }

            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(
                view: WebView,
                url: String
            ): Boolean {
                return handleMainUrl(Uri.parse(url))
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: android.webkit.WebResourceError?
            ) {
                super.onReceivedError(view, request, error)

                if (request?.isForMainFrame == true && !hasInternet()) {
                    showOffline(true)
                }
            }
        }

        webView.setDownloadListener(
            DownloadListener {
                url,
                userAgent,
                contentDisposition,
                mimeType,
                _ ->

                try {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setMimeType(mimeType)
                        .addRequestHeader("User-Agent", userAgent)
                        .addRequestHeader(
                            "Cookie",
                            CookieManager.getInstance().getCookie(url) ?: ""
                        )
                        .setTitle("মানিকগঞ্জ সংবাদচিত্র - Download")
                        .setDescription("ফাইল ডাউনলোড হচ্ছে")
                        .setNotificationVisibility(
                            DownloadManager.Request
                                .VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                        )
                        .setDestinationInExternalPublicDir(
                            Environment.DIRECTORY_DOWNLOADS,
                            android.webkit.URLUtil.guessFileName(
                                url,
                                contentDisposition,
                                mimeType
                            )
                        )

                    (getSystemService(DOWNLOAD_SERVICE) as DownloadManager)
                        .enqueue(request)

                    Toast.makeText(
                        this,
                        "ডাউনলোড শুরু হয়েছে",
                        Toast.LENGTH_SHORT
                    ).show()

                } catch (e: Exception) {
                    Toast.makeText(
                        this,
                        "ডাউনলোড করা যায়নি: ${e.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        root.addView(
            progress,
            LinearLayout.LayoutParams(-1, 5)
        )

        root.addView(
            webView,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        root.addView(
            offlineView,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        setContentView(root)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (offlineView.visibility == View.VISIBLE) {
                        showExitDialog()
                    } else if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        showExitDialog()
                    }
                }
            }
        )

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            loadWebsite()
        }
    }

    // =====================================
    // NATIVE PDF SHARE BRIDGE
    // =====================================

    inner class PdfShareBridge {

        @JavascriptInterface
        fun sharePdf(base64: String, fileName: String) {

            try {
                if (base64.isBlank()) {
                    throw IllegalArgumentException("PDF ফাইল খালি")
                }

                // File name নিরাপদ করা
                val safeName = fileName
                    .substringAfterLast("/")
                    .substringAfterLast("\\")
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .ifBlank { "Event_Report.pdf" }
                    .let {
                        if (it.endsWith(".pdf", ignoreCase = true)) {
                            it
                        } else {
                            "$it.pdf"
                        }
                    }

                // Shared cache directory
                val sharedDir = File(cacheDir, "shared")

                if (!sharedDir.exists() && !sharedDir.mkdirs()) {
                    throw IllegalStateException(
                        "Temporary folder তৈরি করা যায়নি"
                    )
                }

                // Base64 থেকে PDF তৈরি
                val pdfBytes = Base64.decode(
                    base64,
                    Base64.DEFAULT
                )

                if (pdfBytes.isEmpty()) {
                    throw IllegalArgumentException("PDF ডেটা পাওয়া যায়নি")
                }

                val pdfFile = File(sharedDir, safeName)
                pdfFile.writeBytes(pdfBytes)

                // FileProvider URI
                val pdfUri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "$packageName.fileprovider",
                    pdfFile
                )

                // Android Native Share
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"

                    putExtra(
                        Intent.EXTRA_STREAM,
                        pdfUri
                    )

                    clipData = ClipData.newUri(
                        contentResolver,
                        safeName,
                        pdfUri
                    )

                    addFlags(
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }

                runOnUiThread {
                    try {
                        startActivity(
                            Intent.createChooser(
                                shareIntent,
                                "PDF শেয়ার করুন"
                            )
                        )
                    } catch (e: Exception) {
                        Toast.makeText(
                            this@MainActivity,
                            "Share Sheet খোলা যায়নি: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

            } catch (e: Exception) {
                runOnUiThread {
                    Toast.makeText(
                        this@MainActivity,
                        "PDF Share Error: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    // Existing text share bridge
    inner class AppBridge {

        @JavascriptInterface
        fun share(text: String) {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }

                startActivity(
                    Intent.createChooser(intent, "শেয়ার করুন")
                )
            }
        }
    }

    // Main URL Handler
    private fun handleMainUrl(uri: Uri): Boolean {
        return when (uri.scheme?.lowercase()) {
            "http", "https" -> false
            "about" -> false

            "tel", "mailto", "sms", "geo" -> {
                openExternal(uri)
                true
            }

            "intent" -> {
                openIntentUrl(uri.toString())
                true
            }

            else -> true
        }
    }

    // Popup URL Handler
    private fun handlePopupUrl(uri: Uri): Boolean {
        return when (uri.scheme?.lowercase()) {
            "about" -> false

            "http", "https" -> {
                webView.post {
                    showOffline(false)
                    webView.loadUrl(uri.toString())
                }
                true
            }

            "tel", "mailto", "sms", "geo" -> {
                openExternal(uri)
                true
            }

            "intent" -> {
                openIntentUrl(uri.toString())
                true
            }

            else -> true
        }
    }

    private fun openIntentUrl(url: String) {
        try {
            val intent = Intent.parseUri(
                url,
                Intent.URI_INTENT_SCHEME
            )

            val fallbackUrl =
                intent.getStringExtra("browser_fallback_url")

            if (
                !fallbackUrl.isNullOrBlank() &&
                (
                    fallbackUrl.startsWith("https://") ||
                    fallbackUrl.startsWith("http://")
                )
            ) {
                webView.loadUrl(fallbackUrl)
                return
            }

            intent.component = null
            intent.selector = null
            startActivity(intent)

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "এই লিংকটি খোলা যাচ্ছে না",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun createOfflineView(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = android.view.Gravity.CENTER
            setPadding(28, 24, 28, 24)
            setBackgroundColor(0xFFF4F7FC.toInt())

            addView(TextView(this@MainActivity).apply {
                text = "ইন্টারনেট সংযোগ পাওয়া যাচ্ছে না"
                textSize = 21f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setTextColor(0xFF173B70.toInt())
                gravity = android.view.Gravity.CENTER
            })

            addView(TextView(this@MainActivity).apply {
                text = "আপনার ইন্টারনেট সংযোগ পরীক্ষা করে আবার চেষ্টা করুন।"
                textSize = 15f
                setTextColor(0xFF555555.toInt())
                gravity = android.view.Gravity.CENTER
                setPadding(0, 12, 0, 18)
            })

            addView(Button(this@MainActivity).apply {
                text = "আবার চেষ্টা করুন"
                setOnClickListener {
                    loadWebsite()
                }
            })

            visibility = View.GONE
        }
    }

    private fun hasInternet(): Boolean {
        val cm = getSystemService(
            CONNECTIVITY_SERVICE
        ) as ConnectivityManager

        val network: Network = cm.activeNetwork ?: return false

        val caps = cm.getNetworkCapabilities(network) ?: return false

        return caps.hasCapability(
            NetworkCapabilities.NET_CAPABILITY_INTERNET
        )
    }

    private fun showOffline(show: Boolean) {
        runOnUiThread {
            offlineView.visibility =
                if (show) View.VISIBLE else View.GONE

            webView.visibility =
                if (show) View.GONE else View.VISIBLE
        }
    }

    private fun loadWebsite() {
        if (hasInternet()) {
            showOffline(false)
            webView.loadUrl(startUrl)
        } else {
            showOffline(true)
        }
    }

    private fun openExternal(uri: Uri) {
        try {
            val intent = when (uri.scheme?.lowercase()) {
                "tel" -> Intent(Intent.ACTION_DIAL, uri)
                "mailto" -> Intent(Intent.ACTION_SENDTO, uri)
                "sms" -> Intent(Intent.ACTION_SENDTO, uri)
                "geo" -> Intent(Intent.ACTION_VIEW, uri)
                else -> return
            }

            startActivity(intent)

        } catch (e: ActivityNotFoundException) {
            Toast.makeText(
                this,
                "এই লিংক খোলার উপযুক্ত অ্যাপ পাওয়া যায়নি",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "লিংকটি খোলা যাচ্ছে না",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun showExitDialog() {
        AlertDialog.Builder(this)
            .setTitle("অ্যাপ বন্ধ করবেন?")
            .setMessage(
                "আপনি কি মানিকগঞ্জ সংবাদচিত্র থেকে বের হতে চান?"
            )
            .setNegativeButton("না", null)
            .setPositiveButton("হ্যাঁ") { _, _ ->
                finish()
            }
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        fileChooserCallback?.onReceiveValue(null)
        fileChooserCallback = null

        if (::webView.isInitialized) {
            webView.removeJavascriptInterface("AndroidApp")
            webView.removeJavascriptInterface("AndroidPdfShare")
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.destroy()
        }

        super.onDestroy()
    }
}
