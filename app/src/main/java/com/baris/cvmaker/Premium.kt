package com.baris.cvmaker

import android.app.Activity
import com.android.billingclient.api.*

/** Tek seferlik "Premium". Play Console'daki ürün kimliği birebir aynı olmalı. */
private const val PRODUCT = "premium_lifetime"

class Premium(private val activity: Activity, private val onChange: () -> Unit) : PurchasesUpdatedListener {
  private val prefs = activity.getSharedPreferences("premium", Activity.MODE_PRIVATE)
  var active = prefs.getBoolean("on", false); private set
  var price = ""; private set
  private var product: ProductDetails? = null
  private val client = BillingClient.newBuilder(activity).setListener(this)
    .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
    .enableAutoServiceReconnection().build()

  fun start() = client.startConnection(object : BillingClientStateListener {
    override fun onBillingSetupFinished(r: BillingResult) {
      if (r.responseCode == BillingClient.BillingResponseCode.OK) { query(); restore() }
    }
    override fun onBillingServiceDisconnected() {}
  })

  private fun query() {
    val item = QueryProductDetailsParams.Product.newBuilder().setProductId(PRODUCT)
      .setProductType(BillingClient.ProductType.INAPP).build()
    client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(item)).build()) { _, res ->
      product = res.productDetailsList.firstOrNull()
      price = product?.oneTimePurchaseOfferDetails?.formattedPrice ?: ""
      activity.runOnUiThread { onChange() }
    }
  }

  // İade edilen satın alma burada premium'u geri kapatır
  fun restore() {
    if (!client.isReady) return
    val q = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
    client.queryPurchasesAsync(q) { r, list ->
      if (r.responseCode == BillingClient.BillingResponseCode.OK) handle(list, true)
    }
  }

  fun buy(): Boolean {
    val p = product ?: return false
    val params = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p)
    p.oneTimePurchaseOfferDetails?.offerToken?.takeIf { it.isNotEmpty() }?.let { params.setOfferToken(it) }
    client.launchBillingFlow(activity, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(params.build())).build())
    return true
  }

  override fun onPurchasesUpdated(r: BillingResult, list: MutableList<Purchase>?) {
    if (r.responseCode == BillingClient.BillingResponseCode.OK && list != null) handle(list, false)
    else if (r.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) restore()
  }

  // Bekleyen ödeme hak vermez; onaylanmayan satın alma 3 gün içinde iade edilir
  private fun handle(list: List<Purchase>, full: Boolean) {
    val owned = list.filter { PRODUCT in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }
    owned.filter { !it.isAcknowledged }.forEach {
      client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(it.purchaseToken).build()) {}
    }
    if (owned.isEmpty() && !full) return
    active = owned.isNotEmpty()
    prefs.edit().putBoolean("on", active).apply()
    activity.runOnUiThread { onChange() }
  }

  fun close() = client.endConnection()
}
