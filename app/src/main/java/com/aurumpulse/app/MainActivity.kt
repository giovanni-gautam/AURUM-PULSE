package com.aurumpulse.app

import android.Manifest
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Message
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var popupWebView: WebView? = null
    private var popupDialog: AlertDialog? = null
    private val pendingWebRequests = mutableListOf<PermissionRequest>()
    private var pendingGeoCallback: GeolocationPermissions.Callback? = null
    private var pendingGeoOrigin: String? = null
    private var permissionRequestInFlight = false

    companion object {
        private const val APP_URL = "https://script.google.com/macros/s/AKfycbzmszpBOR1ZPAKoCFxQ3Vu5yW7CJz-sfh4uIq7Bs-zIor0OhFCPznf9fnmq3VG5WgPo6A/exec"
        private val RUNTIME_PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionRequestInFlight = false
        completePendingPermissions()
        if (!has(Manifest.permission.CAMERA)) {
            Toast.makeText(this, "Camera permission is required for LIVE GPS SELFIE.", Toast.LENGTH_LONG).show()
        }
        if (!hasLocation()) {
            Toast.makeText(this, "Location permission is required for LIVE GPS SELFIE.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11, 27, 49)
        window.navigationBarColor = Color.rgb(11, 27, 49)
        webView = WebView(this)
        setContentView(webView)
        configureWebView(webView)
        webView.loadUrl(APP_URL)
    }

    private fun configureWebView(view: WebView) {
        view.setBackgroundColor(Color.WHITE)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            loadsImagesAutomatically = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = false
            displayZoomControls = false
            setGeolocationEnabled(true)
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean = false
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val secureOrigin = request.origin.scheme.equals("https", ignoreCase = true)
                    val wantsCamera = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    if (!secureOrigin || !wantsCamera) {
                        request.deny()
                        return@runOnUiThread
                    }
                    if (has(Manifest.permission.CAMERA)) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    } else {
                        pendingWebRequests.add(request)
                        requestRuntimePermissions()
                    }
                }
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String,
                callback: GeolocationPermissions.Callback
            ) {
                runOnUiThread {
                    if (!origin.startsWith("https://", ignoreCase = true)) {
                        callback.invoke(origin, false, false)
                    } else if (hasLocation()) {
                        callback.invoke(origin, true, false)
                    } else {
                        pendingGeoOrigin = origin
                        pendingGeoCallback = callback
                        requestRuntimePermissions()
                    }
                }
            }

            override fun onCreateWindow(
                view: WebView,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: Message
            ): Boolean {
                val popup = WebView(this@MainActivity)
                configureWebView(popup)
                val frame = FrameLayout(this@MainActivity)
                frame.addView(
                    popup,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
                popupDialog = AlertDialog.Builder(this@MainActivity)
                    .setView(frame)
                    .setOnDismissListener {
                        popup.stopLoading()
                        popup.loadUrl("about:blank")
                        popup.destroy()
                        if (popupWebView === popup) popupWebView = null
                        popupDialog = null
                    }
                    .create()
                popupWebView = popup
                popupDialog?.show()
                val transport = resultMsg.obj as WebView.WebViewTransport
                transport.webView = popup
                resultMsg.sendToTarget()
                return true
            }

            override fun onCloseWindow(window: WebView) {
                runOnUiThread { popupDialog?.dismiss() }
            }
        }
    }

    private fun has(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasLocation(): Boolean =
        has(Manifest.permission.ACCESS_FINE_LOCATION) ||
            has(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun requestRuntimePermissions() {
        if (permissionRequestInFlight) return
        val missing = RUNTIME_PERMISSIONS.filter { !has(it) }
        if (missing.isEmpty()) {
            completePendingPermissions()
        } else {
            permissionRequestInFlight = true
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun completePendingPermissions() {
        val iterator = pendingWebRequests.iterator()
        while (iterator.hasNext()) {
            val request = iterator.next()
            if (has(Manifest.permission.CAMERA) &&
                request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
            } else {
                request.deny()
            }
            iterator.remove()
        }
        pendingGeoCallback?.let { callback ->
            val origin = pendingGeoOrigin ?: APP_URL
            callback.invoke(origin, hasLocation(), false)
        }
        pendingGeoCallback = null
        pendingGeoOrigin = null
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (popupDialog?.isShowing == true) {
            popupDialog?.dismiss()
        } else if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        popupDialog?.dismiss()
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
