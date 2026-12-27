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

  // Android 13+ geri hareketi setTab() içindeki OnBackInvokedCallback ile yönetilir; bu yalnızca eski sürümler için
  @android.annotation.SuppressLint("GestureBackNavigation")
  @Deprecated("Deprecated in Java")
  override fun onBackPressed() { if (canGoBack) goHome() else super.onBackPressed() }

  override fun onCreate(b: Bundle?) {
    super.onCreate(b)
    web = WebView(this)
    ads = Ads(this)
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

  override fun onResume() { super.onResume(); resumed = true; ads.banner.resume() }
  override fun onPause() { resumed = false; ads.banner.pause(); super.onPause() }
  override fun onDestroy() { adDialog?.dismiss(); ads.banner.destroy(); super.onDestroy() }

  private fun push() = web.evaluateJavascript(
    "window.setStatus&&setStatus(${ads.openThemes},${ads.privacyRequired})", null)

  private fun toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()

  private fun pickFile(action: String, req: Int) {
    val i = Intent(action).addCategory(Intent.CATEGORY_OPENABLE)
      .setType(if (req == 2) "application/json" else "*/*").putExtra(Intent.EXTRA_TITLE, "cv-backup.json")
    runCatching { startActivityForResult(i, req) }.onFailure { toast(R.string.file_error) }
  }

  private var adDialog: AlertDialog? = null
  private var resumed = false

  /** onEarned ödül anında, then reklam sonuna kadar izlenip kapatılınca çalışır. */
  private fun watchAd(onEarned: () -> Unit, then: () -> Unit) {
    if (adDialog?.isShowing == true) return
    if (ads.rewardReady) return showAd(onEarned, then)
    var done = false
    var waiter: (Boolean) -> Unit = {}
    val timeout = Runnable { waiter(false) }
    val handler = Handler(Looper.getMainLooper())
    waiter = waiter@{ ok ->
      if (done) return@waiter
      done = true
      handler.removeCallbacks(timeout); ads.cancelWait(waiter)
      adDialog?.dismiss()
      if (isFinishing || isDestroyed) return@waiter
      // Arka plandayken reklam açma; kullanıcı dönünce butona yeniden basar
      if (!ok) adFailed(onEarned, then) else if (resumed) showAd(onEarned, then)
    }
    adDialog = AlertDialog.Builder(this).setMessage(R.string.ad_loading)
      .setNegativeButton(android.R.string.cancel) { d, _ -> d.cancel() }
      .setOnCancelListener { done = true; handler.removeCallbacks(timeout); ads.cancelWait(waiter) }
      .show()
    handler.postDelayed(timeout, 15_000)
    ads.whenReady(waiter)
  }

  private fun showAd(onEarned: () -> Unit, then: () -> Unit) =
    ads.showReward(onEarned, { if (it) then() else toast(R.string.ad_skipped) }, { adFailed(onEarned, then) })

  private fun adFailed(onEarned: () -> Unit, then: () -> Unit) {
    adDialog = AlertDialog.Builder(this).setMessage(R.string.ad_failed)
      .setPositiveButton(R.string.retry) { _, _ -> window.decorView.post { watchAd(onEarned, then) } }
      .setNegativeButton(android.R.string.cancel, null).show()
  }

  private fun savePdf(name: String) {
    if (ads.pdfCredit) printCv(name) else watchAd({ ads.pdfCredit = true }) { printCv(name) }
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
        web.postDelayed({ job?.let { if (!it.isCancelled && !it.isFailed) ads.pdfCredit = false } }, 600)
      }
    }
    val attrs = PrintAttributes.Builder().setMediaSize(if (java.util.Locale.getDefault().country in setOf("US", "CA", "MX")) PrintAttributes.MediaSize.NA_LETTER else PrintAttributes.MediaSize.ISO_A4)
      .setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
    job = (getSystemService(PRINT_SERVICE) as PrintManager).print(name, adapter, attrs)
  }

  inner class Bridge {
    @JavascriptInterface fun print(name: String) = runOnUiThread { savePdf(name) }
    @JavascriptInterface fun ready() = runOnUiThread { push() }
    @JavascriptInterface fun unlock(theme: Int) = runOnUiThread {
      watchAd({ ads.unlockTheme(theme) }) { push(); web.evaluateJavascript("set('th',$theme)", null) }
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
