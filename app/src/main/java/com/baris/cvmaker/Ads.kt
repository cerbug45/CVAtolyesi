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
      override fun onAdLoaded(a: RewardedAd) { reward = a; loading = false }
      override fun onAdFailedToLoad(e: LoadAdError) { loading = false }
    })
  }

  /** Ödüllü reklam. onEarned yalnızca reklam sonuna kadar izlenip kapatılınca çalışır. */
  fun showReward(onEarned: () -> Unit, onSkipped: () -> Unit): Boolean {
    if (showing) return true
    // Açılışta internet yoksa SDK başlamamış olabilir; yeniden dene
    if (!started) { start(); return false }
    val ad = reward ?: run { loadReward(); return false }
    reward = null
    showing = true
    var earned = false
    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
      override fun onAdDismissedFullScreenContent() {
        showing = false; loadReward()
        if (earned) onEarned() else onSkipped()
      }
      override fun onAdFailedToShowFullScreenContent(e: AdError) { showing = false; loadReward() }
    }
    ad.show(activity) { earned = true }
    return true
  }

  /** Bir ödüllü reklam yalnızca seçilen temayı 24 saatliğine açar. */
  fun unlockTheme(i: Int) = prefs.edit().putLong("theme_$i", System.currentTimeMillis() + 86_400_000).apply()

  /** İzlenen reklam, PDF gerçekten kaydedilene kadar geçerli kalır (yazdırma iptal edilirse tekrar izletilmez). */
  var pdfCredit
    get() = prefs.getBoolean("pdf", false)
    set(v) = prefs.edit().putBoolean("pdf", v).apply()
}
