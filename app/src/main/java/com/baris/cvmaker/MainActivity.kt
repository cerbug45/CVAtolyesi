package com.baris.cvmaker

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.*
import android.print.*
import android.webkit.*
import android.widget.*
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import android.content.res.Configuration
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat.Type
import org.json.JSONObject

class MainActivity : Activity() {
  private lateinit var web: WebView
  private lateinit var ads: Ads
  private lateinit var premium: Premium
  private var files: ValueCallback<Array<Uri>>? = null

  private var backup: String? = null
  private var backCallback: Any? = null

  private fun setTab(i: Int) {
    canGoBack = i != 0
    if (Build.VERSION.SDK_INT < 33) return
    val cb = (backCallback as OnBackInvokedCallback?) ?: OnBackInvokedCallback { goHome() }.also { backCallback = it }
    onBackInvokedDispatcher.unregisterOnBackInvokedCallback(cb)
    if (canGoBack) onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb)
  }
  private var canGoBack = false
  private fun goHome() = web.evaluateJavascript("tab(0)", null)

  @Deprecated("Deprecated in Java")
  override fun onBackPressed() { if (canGoBack) goHome() else super.onBackPressed() }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    web = WebView(this)
    premium = Premium(this) { ads.update(); push() }
    ads = Ads(this) { premium.active }
    ads.onConsent = { push() }
    val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
    root.addView(ads.banner, LinearLayout.LayoutParams(-1, -2))
    root.setBackgroundColor(getColor(R.color.app_bg))
    web.setBackgroundColor(getColor(R.color.app_bg))
    setContentView(root)
    val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
    WindowCompat.getInsetsController(window, root).apply {
      isAppearanceLightStatusBars = !night; isAppearanceLightNavigationBars = !night
    }
    ViewCompat.setOnApplyWindowInsetsListener(root) { v, i ->
      val s = i.getInsets(Type.systemBars() or Type.ime())
      v.setPadding(s.left, s.top, s.right, s.bottom)
      ads.typing = i.isVisible(Type.ime()); i
    }
    web.settings.javaScriptEnabled = true
    web.settings.domStorageEnabled = true
    web.addJavascriptInterface(Bridge(), "App")
    web.webChromeClient = object : WebChromeClient() {
      override fun onJsAlert(w: WebView, url: String, msg: String, r: JsResult): Boolean {
        AlertDialog.Builder(this@MainActivity).setMessage(msg)
          .setPositiveButton(android.R.string.ok) { _, _ -> r.confirm() }
          .setOnCancelListener { r.cancel() }.show()
        return true
      }
      override fun onJsConfirm(w: WebView, url: String, msg: String, r: JsResult): Boolean {
        AlertDialog.Builder(this@MainActivity).setMessage(msg)
          .setPositiveButton(android.R.string.ok) { _, _ -> r.confirm() }
          .setNegativeButton(android.R.string.cancel) { _, _ -> r.cancel() }
          .setOnCancelListener { r.cancel() }.show()
        return true
      }
      override fun onShowFileChooser(w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams): Boolean {
        files?.onReceiveValue(null); files = cb
        startActivityForResult(p.createIntent(), 1); return true
      }
    }
    web.loadUrl("file:///android_asset/index.html")
    premium.start()
    ads.start()
  }

  @Deprecated("Deprecated in Java")
  override fun onActivityResult(req: Int, res: Int, data: Intent?) {
    if (req == 2 || req == 3) {
      val uri = data?.data ?: return
      if (res != RESULT_OK) return
      runCatching {
        if (req == 2) {
          contentResolver.openOutputStream(uri, "wt")!!.use { it.write(backup!!.toByteArray()) }
          toast(R.string.backup_ok)
        } else {
          val text = contentResolver.openInputStream(uri)!!.bufferedReader().use { r ->
            val buf = CharArray(4_000_000); var n = 0
            while (n < buf.size) { val c = r.read(buf, n, buf.size - n); if (c < 0) break; n += c }
            String(buf, 0, n)
          }
          web.evaluateJavascript("loadBackup(${JSONObject.quote(text)})", null)
        }
      }.onFailure { toast(R.string.file_error) }
    }
    if (req == 1) { files?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data)); files = null }
  }

  override fun onResume() { super.onResume(); premium.restore(); ads.banner.resume() }
  override fun onPause() { ads.banner.pause(); super.onPause() }
  override fun onDestroy() { premium.close(); ads.banner.destroy(); super.onDestroy() }

  private fun push() = web.evaluateJavascript(
    "window.setStatus&&setStatus(${premium.active},${ads.rewardUntil},${JSONObject.quote(premium.price)},${ads.privacyRequired})", null)

  private fun toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()

  private fun pickFile(action: String, req: Int) {
    val i = Intent(action).addCategory(Intent.CATEGORY_OPENABLE)
      .setType(if (req == 2) "application/json" else "*/*").putExtra(Intent.EXTRA_TITLE, "cv-backup.json")
    runCatching { startActivityForResult(i, req) }.onFailure { toast(R.string.file_error) }
  }

  private fun printCv(name: String) {
    val inner = web.createPrintDocumentAdapter(name)
    var job: PrintJob? = null
    val adapter = object : PrintDocumentAdapter() {
      override fun onStart() = inner.onStart()
      override fun onLayout(o: PrintAttributes?, n: PrintAttributes, c: CancellationSignal?, cb: LayoutResultCallback, e: Bundle?) =
        inner.onLayout(o, n, c, cb, e)
      override fun onWrite(p: Array<out PageRange>, f: ParcelFileDescriptor, c: CancellationSignal, cb: WriteResultCallback) =
        inner.onWrite(p, f, c, cb)
      override fun onFinish() {
        inner.onFinish()
        web.postDelayed({ job?.let { if (!it.isCancelled && !it.isFailed) ads.afterExport() } }, 600)
      }
    }
    val attrs = PrintAttributes.Builder().setMediaSize(if (java.util.Locale.getDefault().country in setOf("US", "CA", "MX")) PrintAttributes.MediaSize.NA_LETTER else PrintAttributes.MediaSize.ISO_A4)
      .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
    job = (getSystemService(PRINT_SERVICE) as PrintManager).print(name, adapter, attrs)
  }

  inner class Bridge {
    @JavascriptInterface fun print(name: String) = runOnUiThread { printCv(name) }
    @JavascriptInterface fun ready() = runOnUiThread { push() }
    @JavascriptInterface fun buy() = runOnUiThread { if (!premium.buy()) toast(R.string.store_wait) }
    @JavascriptInterface fun restore() = runOnUiThread { premium.restore() }
    @JavascriptInterface fun unlock() = runOnUiThread {
      if (!ads.showReward { push(); web.evaluateJavascript("set('th',want)", null) }) toast(R.string.ad_wait)
    }
    @JavascriptInterface fun tab(i: Int) = runOnUiThread { setTab(i) }
    @JavascriptInterface fun backup(json: String) = runOnUiThread {
      backup = json
      pickFile(Intent.ACTION_CREATE_DOCUMENT, 2)
    }
    @JavascriptInterface fun load() = runOnUiThread { pickFile(Intent.ACTION_OPEN_DOCUMENT, 3) }
    @JavascriptInterface fun privacy() = runOnUiThread {
      com.google.android.ump.UserMessagingPlatform.showPrivacyOptionsForm(this@MainActivity) {}
    }
  }
}
