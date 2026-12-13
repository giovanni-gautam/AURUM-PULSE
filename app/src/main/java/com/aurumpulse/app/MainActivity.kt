package com.aurumpulse.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.webkit.*
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pendingRequest: PermissionRequest? = null
    private var geoCallback: GeolocationPermissions.Callback? = null
    private var geoOrigin: String? = null
    private var portalLoaded = false

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        finishPending()
        if (!has(Manifest.permission.CAMERA)) {
            Toast.makeText(this, "Camera permission is required for LIVE GPS SELFIE.", Toast.LENGTH_LONG).show()
        }
        if (!portalLoaded) loadPortal()
    }

    companion object {
        private const val APP_URL = "https://script.google.com/macros/s/AKfycbzmszpBOR1ZPAKoCFxQ3Vu5yW7CJz-sfh4uIq7Bs-zIor0OhFCPznf9fnmq3VG5WgPo6A/exec"
        private val PERMISSIONS = arrayOf(
            Manifest.permission.CAMERA,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(11, 27, 49)
        window.navigationBarColor = Color.rgb(11, 27, 49)
        webView = WebView(this)
        setContentView(webView)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
        }
        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    val wantsCamera = request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)
                    if (wantsCamera && has(Manifest.permission.CAMERA)) {
                        request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
                    } else if (wantsCamera) {
                        pendingRequest = request
                        askPermissions()
                    } else {
                        request.deny()
                    }
                }
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
                if (hasLocation()) callback.invoke(origin, true, false)
                else {
                    geoOrigin = origin
                    geoCallback = callback
                    askPermissions()
                }
            }
        }

        // Ask Android for camera and location access before opening the portal.
        val missing = PERMISSIONS.filter { !has(it) }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        } else {
            loadPortal()
        }
    }

    private fun loadPortal() {
        if (portalLoaded) return
        portalLoaded = true
        webView.loadUrl(APP_URL)
    }

    private fun has(permission: String) =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun hasLocation() =
        has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun askPermissions() {
        val missing = PERMISSIONS.filter { !has(it) }
        if (missing.isNotEmpty()) permissionLauncher.launch(missing.toTypedArray())
        else finishPending()
    }

    private fun finishPending() {
        pendingRequest?.let { request ->
            if (has(Manifest.permission.CAMERA) &&
                request.resources.contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) {
                request.grant(arrayOf(PermissionRequest.RESOURCE_VIDEO_CAPTURE))
            } else {
                request.deny()
            }
            pendingRequest = null
        }
        geoCallback?.invoke(geoOrigin ?: APP_URL, hasLocation(), false)
        geoCallback = null
        geoOrigin = null
    }

    @Deprecated("Deprecated in Android API")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) webView.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }
}
