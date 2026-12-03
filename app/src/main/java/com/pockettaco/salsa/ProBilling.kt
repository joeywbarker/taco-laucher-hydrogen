package com.pockettaco.salsa

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Manages the optional one-time "Taco Pro" in-app upgrade via Google Play Billing.
 * Configure the managed one-time product ID [PRODUCT_ID] in Google Play Console
 * under Monetize -> Products -> In-app products.
 */
object ProBilling {
    const val PRODUCT_ID = "taco_pro_lifetime"

    var isPro by mutableStateOf(false)
        private set
    var showBadge by mutableStateOf(true)
        private set
    var priceLabel by mutableStateOf<String?>(null)
        private set
    var pendingPurchase by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var billingAvailable by mutableStateOf(false)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var client: BillingClient? = null
    private var prefs: SharedPreferences? = null
    private var productDetails: ProductDetails? = null
    private var connecting = false

    private val purchasesListener = PurchasesUpdatedListener { billingResult, purchases ->
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    scope.launch { handlePurchases(purchases, notifySuccess = true) }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                busy = false
                statusMessage = null
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                busy = false
                scope.launch { refreshPurchases(userTriggered = true) }
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE -> {
                busy = false
                statusMessage = "Google Play Billing is unavailable on this device right now."
            }
            else -> {
                busy = false
                statusMessage = billingResult.debugMessage.takeIf { it.isNotBlank() }
                    ?: "Could not complete purchase (code ${billingResult.responseCode})."
            }
        }
    }

    fun init(context: Context) {
        val appCtx = context.applicationContext
        if (prefs == null) {
            prefs = appCtx.getSharedPreferences("taco", Context.MODE_PRIVATE)
            isPro = prefs?.getBoolean("proUnlocked", false) == true
            showBadge = prefs?.getBoolean("proBadge", true) != false
        }
        if (client == null) {
            client = BillingClient.newBuilder(appCtx)
                .setListener(purchasesListener)
                .enablePendingPurchases(
                    PendingPurchasesParams.newBuilder()
                        .enableOneTimeProducts()
                        .build()
                )
                .enableAutoServiceReconnection()
                .build()
        }
        ensureConnectedAndSync()
    }

    fun setBadgeVisible(visible: Boolean) {
        showBadge = visible
        prefs?.edit()?.putBoolean("proBadge", visible)?.apply()
    }

    fun onResume() {
        if (client != null) ensureConnectedAndSync()
    }

    fun clearStatus() {
        statusMessage = null
    }

    fun end() {
        runCatching { client?.endConnection() }
        client = null
        productDetails = null
        connecting = false
    }

    fun launchUpgrade(activity: Activity) {
        if (isPro) {
            statusMessage = "Taco Pro is already active on this Google Play account."
            return
        }
        statusMessage = null
        scope.launch {
            busy = true
            val ready = awaitConnected()
            if (!ready) {
                busy = false
                statusMessage = "Google Play Store is not available on this device."
                return@launch
            }
            val details = productDetails ?: queryProDetails()
            if (details == null) {
                busy = false
                statusMessage = "Taco Pro ($PRODUCT_ID) is not available from Google Play yet. " +
                    "Verify the app is installed from Google Play or the product is active in Play Console."
                return@launch
            }
            val offerDetails = details.oneTimePurchaseOfferDetailsList?.firstOrNull()
                ?: details.oneTimePurchaseOfferDetails
            val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
                .setProductDetails(details)
            offerDetails?.offerToken?.takeIf { it.isNotEmpty() }?.let { token ->
                productParamsBuilder.setOfferToken(token)
            }
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
                .build()
            val c = client
            if (c == null) {
                busy = false
                statusMessage = "Google Play Billing is not ready yet. Please try again."
                return@launch
            }
            val result = c.launchBillingFlow(activity, flowParams)
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                busy = false
                if (result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
                    statusMessage = result.debugMessage.takeIf { it.isNotBlank() }
                        ?: "Could not open Google Play checkout (code ${result.responseCode})."
                }
            } else {
                busy = false
            }
        }
    }

    fun restorePurchases() {
        statusMessage = "Checking Google Play purchases…"
        scope.launch {
            busy = true
            val ready = awaitConnected()
            if (!ready) {
                busy = false
                statusMessage = "Google Play Store is not available on this device."
                return@launch
            }
            queryProDetails()
            refreshPurchases(userTriggered = true)
            busy = false
        }
    }

    private fun ensureConnectedAndSync() {
        val c = client ?: return
        if (c.isReady) {
            billingAvailable = true
            scope.launch {
                queryProDetails()
                refreshPurchases(userTriggered = false)
            }
            return
        }
        if (connecting) return
        connecting = true
        c.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connecting = false
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    billingAvailable = true
                    scope.launch {
                        queryProDetails()
                        refreshPurchases(userTriggered = false)
                    }
                } else {
                    billingAvailable = false
                }
            }

            override fun onBillingServiceDisconnected() {
                connecting = false
            }
        })
    }

    private suspend fun awaitConnected(): Boolean {
        val c = client ?: return false
        if (c.isReady) {
            billingAvailable = true
            return true
        }
        return kotlinx.coroutines.suspendCancellableCoroutine { cont ->
            connecting = true
            c.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    connecting = false
                    val ok = result.responseCode == BillingClient.BillingResponseCode.OK
                    billingAvailable = ok
                    if (cont.isActive) cont.resume(ok) {}
                }

                override fun onBillingServiceDisconnected() {
                    connecting = false
                    if (cont.isActive) cont.resume(false) {}
                }
            })
        }
    }

    private suspend fun queryProDetails(): ProductDetails? {
        val c = client ?: return null
        if (!c.isReady) return null
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build()
                )
            )
            .build()
        val result = withContext(Dispatchers.IO) { c.queryProductDetails(params) }
        if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            val found = result.productDetailsList?.firstOrNull { it.productId == PRODUCT_ID }
            productDetails = found
            val offer = found?.oneTimePurchaseOfferDetailsList?.firstOrNull()
                ?: found?.oneTimePurchaseOfferDetails
            priceLabel = offer?.formattedPrice
            return found
        }
        return null
    }

    private suspend fun refreshPurchases(userTriggered: Boolean) {
        val c = client ?: return
        if (!c.isReady) return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        val result = withContext(Dispatchers.IO) { c.queryPurchasesAsync(params) }
        if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
            val matched = handlePurchases(result.purchasesList, notifySuccess = userTriggered)
            if (!matched && !pendingPurchase) {
                setProUnlocked(false)
                if (userTriggered) {
                    statusMessage = "No Taco Pro purchase found on this Google Play account."
                }
            }
        } else if (userTriggered) {
            statusMessage = "Could not check Google Play purchases (code ${result.billingResult.responseCode})."
        }
    }

    private suspend fun handlePurchases(purchases: List<Purchase>, notifySuccess: Boolean): Boolean {
        val proPurchases = purchases.filter { PRODUCT_ID in it.products }
        if (proPurchases.isEmpty()) return false
        var hasPurchased = false
        var hasPending = false
        for (purchase in proPurchases) {
            when (purchase.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    hasPurchased = true
                    if (!purchase.isAcknowledged) {
                        val ackParams = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                        withContext(Dispatchers.IO) {
                            client?.acknowledgePurchase(ackParams)
                        }
                    }
                }
                Purchase.PurchaseState.PENDING -> {
                    hasPending = true
                }
            }
        }
        pendingPurchase = !hasPurchased && hasPending
        if (hasPurchased) {
            setProUnlocked(true)
            if (notifySuccess) {
                statusMessage = "✓ Taco Pro unlocked — thank you!"
            }
            return true
        } else if (hasPending) {
            statusMessage = "Your Google Play payment is pending confirmation."
            return true
        }
        return false
    }

    private fun setProUnlocked(unlocked: Boolean) {
        isPro = unlocked
        prefs?.edit()?.putBoolean("proUnlocked", unlocked)?.apply()
    }
}
