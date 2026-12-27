package com.baris.cvmaker

import android.app.Activity
import android.view.View
import com.google.android.gms.ads.*
import com.google.android.gms.ads.rewarded.*
import com.google.android.ump.*

class Ads(private val activity: Activity) {
  val banner = AdView(activity).apply { adUnitId = BuildConfig.AD_BANNER; setAdSize(AdSize.BANNER) }
  private val prefs = activity.getSharedPreferences("ads", Activity.MODE_PRIVATE)
  private var reward: RewardedAd? = null
  private var started = false
  private var loading = false
  private var showing = false
  private val waiters = mutableListOf<(Boolean) -> Unit>()
  val rewardReady get() = reward != null
  /** Açık temalar: {"tema no": bitiş zamanı} */
  val openThemes: String get() = prefs.all.entries.filter { it.key.startsWith("theme_") }
    .joinToString(",", "{", "}") { "\"${it.key.removePrefix("theme_")}\":${it.value}" }

  var onConsent: () -> Unit = {}
  var typing = false; set(v) { field = v; update() }
  val privacyRequired get() = UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

  fun start() {
    val info = UserMessagingPlatform.getConsentInformation(activity)
    info.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
      UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { init(); onConsent() }
    }, { init() })
    init()
  }

  private fun init() {
    if (started || !UserMessagingPlatform.getConsentInformation(activity).canRequestAds()) return
    started = true
    MobileAds.initialize(activity) {}
    banner.loadAd(AdRequest.Builder().build())
    loadReward()
  }

  fun update() { banner.visibility = if (typing) View.GONE else View.VISIBLE }

  private fun loadReward() {
    if (loading || reward != null) return
    loading = true
    RewardedAd.load(activity, BuildConfig.AD_REWARD, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
      override fun onAdLoaded(a: RewardedAd) { reward = a; loading = false; notifyWaiters(true) }
      override fun onAdFailedToLoad(e: LoadAdError) { loading = false; notifyWaiters(false) }
    })
  }

  private fun notifyWaiters(ok: Boolean) {
    val w = waiters.toList(); waiters.clear(); w.forEach { it(ok) }
  }

  /** Reklam hazır olunca ya da yükleme başarısız olunca bir kez haber verir. */
  fun whenReady(cb: (Boolean) -> Unit) {
    if (reward != null) return cb(true)
    waiters.add(cb)
    // Açılışta internet yoksa SDK başlamamış olabilir; yeniden dene
    if (!started) start() else loadReward()
  }

  fun cancelWait(cb: (Boolean) -> Unit) { waiters.remove(cb) }

  /**
   * Ödüllü reklam. onEarned ödül kazanıldığı anda bir kez çalışır (uygulama kapansa da hak kaybolmaz),
   * onClosed reklam kapanınca, onError reklam gösterilemezse çalışır.
   */
  fun showReward(onEarned: () -> Unit, onClosed: (Boolean) -> Unit, onError: () -> Unit) {
    if (showing) return
    val ad = reward ?: return onError()
    reward = null
    showing = true
    var earned = false
    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
      override fun onAdDismissedFullScreenContent() { showing = false; loadReward(); onClosed(earned) }
      override fun onAdFailedToShowFullScreenContent(e: AdError) { showing = false; loadReward(); onError() }
    }
    ad.show(activity) { if (!earned) { earned = true; onEarned() } }
  }

  /** Bir ödüllü reklam yalnızca seçilen temayı 24 saatliğine açar. */
  fun unlockTheme(i: Int) = prefs.edit().putLong("theme_$i", System.currentTimeMillis() + 86_400_000).apply()

  /** İzlenen reklam, PDF gerçekten kaydedilene kadar geçerli kalır (yazdırma iptal edilirse tekrar izletilmez). */
  var pdfCredit
    get() = prefs.getBoolean("pdf", false)
    set(v) = prefs.edit().putBoolean("pdf", v).apply()
}
