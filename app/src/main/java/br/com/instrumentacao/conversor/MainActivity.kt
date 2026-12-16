package br.com.instrumentacao.conversor

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class MainActivity : AppCompatActivity() {
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val webView = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(AndroidBridge(), "Android")
            loadUrl("file:///android_asset/index.html")
        }
        setContentView(webView)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun getState(): String {
            val state = ConverterState.read(this@MainActivity)
            return JSONObject().apply {
                put("currentMa", state.currentMa)
                put("rangeMin", state.rangeMin)
                put("rangeMax", state.rangeMax)
                put("unit", state.unit)
                put("squareRoot", state.squareRoot)
            }.toString()
        }

        @JavascriptInterface
        fun saveState(
            currentMa: Double,
            rangeMin: Double,
            rangeMax: Double,
            unit: String,
            squareRoot: Boolean
        ): Boolean {
            if (!currentMa.isFinite() || !rangeMin.isFinite() || !rangeMax.isFinite()) return false
            if (rangeMax <= rangeMin || unit.length > 12) return false
            runOnUiThread {
                ConverterState.write(
                    this@MainActivity,
                    ConverterState.Values(
                        currentMa,
                        rangeMin,
                        rangeMax,
                        unit.ifBlank { "bar" },
                        squareRoot
                    )
                )
                ConverterState.updateWidgets(this@MainActivity)
            }
            return true
        }
    }
}
