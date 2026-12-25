package com.baris.cvmaker

import android.app.Activity
import android.view.View
import com.google.android.gms.ads.*
import com.google.android.gms.ads.interstitial.*
import com.google.android.gms.ads.rewarded.*
import com.google.android.ump.*

private const val GAP_MS = 180_000L   // geçiş reklamları arası en az süre
private const val DAILY_MAX = 4       // günlük geçiş reklamı sınırı

class Ads(private val activity: Activity, private val premium: () -> Boolean) {
  val banner = AdView(activity).apply { adUnitId = BuildConfig.AD_BANNER; setAdSize(AdSize.BANNER) }
  private val prefs = activity.getSharedPreferences("ads", Activity.MODE_PRIVATE)
  private var inter: InterstitialAd? = null
  private var reward: RewardedAd? = null
  private var started = false
  val rewardUntil get() = prefs.getLong("until", 0)

  var onConsent: () -> Unit = {}
  var typing = false; set(v) { field = v; update() }
  val privacyRequired get() = UserMessagingPlatform.getConsentInformation(activity).privacyOptionsRequirementStatus ==
    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

  fun start() {
    if (premium()) return update()
    val info = UserMessagingPlatform.getConsentInformation(activity)
    info.requestConsentInfoUpdate(activity, ConsentRequestParameters.Builder().build(), {
      UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { init(); onConsent() }
    }, { init() })
    init()
  }

  private fun init() {
    if (started || premium() || !UserMessagingPlatform.getConsentInformation(activity).canRequestAds()) return
    started = true
    MobileAds.initialize(activity) {}
    banner.loadAd(AdRequest.Builder().build())
    loadInter(); loadReward()
  }

  fun update() { banner.visibility = if (premium() || typing) View.GONE else View.VISIBLE }

  private fun loadInter() = InterstitialAd.load(activity, BuildConfig.AD_INTER, AdRequest.Builder().build(),
    object : InterstitialAdLoadCallback() { override fun onAdLoaded(a: InterstitialAd) { inter = a } })

  private fun loadReward() = RewardedAd.load(activity, BuildConfig.AD_REWARD, AdRequest.Builder().build(),
    object : RewardedAdLoadCallback() { override fun onAdLoaded(a: RewardedAd) { reward = a } })

  /** Yalnızca PDF işi bitince çağrılır. İlk PDF her zaman reklamsız. */
  fun afterExport() {
    val n = prefs.getInt("exports", 0) + 1
    prefs.edit().putInt("exports", n).apply()
    if (premium() || n < 2) return
    val now = System.currentTimeMillis()
    val day = now / 86_400_000
    val shown = if (prefs.getLong("day", 0) == day) prefs.getInt("shown", 0) else 0
    if (now - prefs.getLong("last", 0) < GAP_MS || shown >= DAILY_MAX) return
    val ad = inter ?: return loadInter()
    inter = null
    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
      override fun onAdShowedFullScreenContent() {
        prefs.edit().putLong("last", now).putLong("day", day).putInt("shown", shown + 1).apply()
      }
      override fun onAdDismissedFullScreenContent() = loadInter()
      override fun onAdFailedToShowFullScreenContent(e: AdError) = loadInter()
    }
    ad.show(activity)
  }

  /** ★ temalar için isteğe bağlı ödüllü reklam: 24 saat açar. */
  fun showReward(onEarned: () -> Unit): Boolean {
    val ad = reward ?: run { if (started) loadReward(); return false }
    reward = null
    ad.fullScreenContentCallback = object : FullScreenContentCallback() {
      override fun onAdDismissedFullScreenContent() = loadReward()
      override fun onAdFailedToShowFullScreenContent(e: AdError) = loadReward()
    }
    ad.show(activity) {
      prefs.edit().putLong("until", System.currentTimeMillis() + 86_400_000).apply()
      onEarned()
    }
    return true
  }
}
