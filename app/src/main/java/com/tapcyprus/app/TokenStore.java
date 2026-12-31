package com.tapcyprus.app;

import android.app.Activity;
import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import com.android.billingclient.api.*;

import java.util.ArrayList;
import java.util.List;

public class TokenStore implements PurchasesUpdatedListener {

    private static final String TAG = "TokenStore";

    public static final String PRODUCT_100 = "tokens_100";
    public static final String PRODUCT_500 = "tokens_500";
    public static final String PRODUCT_1000 = "tokens_1000";
    public static final String PRODUCT_2000 = "tokens_2000";

    private static final int[] TOKEN_AMOUNTS = {100, 500, 1000, 2000};
    private static final String[] PRODUCT_IDS = {PRODUCT_100, PRODUCT_500, PRODUCT_1000, PRODUCT_2000};

    private final Context context;
    private BillingClient billingClient;
    private List<ProductDetails> productDetailsList = new ArrayList<>();
    private OnTokensPurchasedListener listener;

    public interface OnTokensPurchasedListener {
        void onTokensPurchased(int tokenAmount);
        void onPurchaseFailed(String reason);
    }

    public TokenStore(Context context) {
        this.context = context;
        setupBillingClient();
    }

    public void setListener(OnTokensPurchasedListener listener) {
        this.listener = listener;
    }

    private void setupBillingClient() {
        billingClient = BillingClient.newBuilder(context)
            .setIsAlternativeBillingOnly(false)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .setListener(this)
            .build();

        billingClient.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult billingResult) {
                if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "Billing client connected");
                    queryProducts();
                } else {
                    Log.e(TAG, "Billing setup failed: " + billingResult.getDebugMessage());
                }
            }

            @Override
            public void onBillingServiceDisconnected() {
                Log.w(TAG, "Billing service disconnected");
            }
        });
    }

    private void queryProducts() {
        List<QueryProductDetailsParams.Product> productList = new ArrayList<>();
        for (String id : PRODUCT_IDS) {
            productList.add(QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.INAPP)
                .build());
        }

        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build();

        billingClient.queryProductDetailsAsync(params, (billingResult, list) -> {
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK && list != null) {
                productDetailsList = list;
                Log.d(TAG, "Found " + list.size() + " products");
            }
        });
    }

    public void purchase(Activity activity, String productId) {
        ProductDetails details = null;
        for (ProductDetails pd : productDetailsList) {
            if (pd.getProductId().equals(productId)) {
                details = pd;
                break;
            }
        }

        if (details == null) {
            if (listener != null) listener.onPurchaseFailed("Product not available");
            return;
        }

        BillingFlowParams flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(List.of(
                BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(details)
                    .build()
            ))
            .build();

        billingClient.launchBillingFlow(activity, flowParams);
    }

    @Override
    public void onPurchasesUpdated(BillingResult billingResult, List<Purchase> purchases) {
        if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
            for (Purchase purchase : purchases) {
                handlePurchase(purchase);
            }
        } else if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.USER_CANCELED) {
            if (listener != null) listener.onPurchaseFailed("Purchase cancelled");
        } else {
            if (listener != null) listener.onPurchaseFailed("Purchase error: " + billingResult.getDebugMessage());
        }
    }

    private void handlePurchase(Purchase purchase) {
        if (purchase.getPurchaseState() != Purchase.PurchaseState.PURCHASED) return;

        if (!purchase.isAcknowledged()) {
            AcknowledgePurchaseParams ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.getPurchaseToken())
                .build();
            billingClient.acknowledgePurchase(ackParams, billingResult -> {
                if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    grantTokens(purchase);
                }
            });
        } else {
            grantTokens(purchase);
        }

        ConsumeParams consumeParams = ConsumeParams.newBuilder()
            .setPurchaseToken(purchase.getPurchaseToken())
            .build();
        billingClient.consumeAsync(consumeParams, (billingResult, purchaseToken) -> {
            Log.d(TAG, "Purchase consumed: " + billingResult.getResponseCode());
        });
    }

    private void grantTokens(Purchase purchase) {
        List<String> products = purchase.getProducts();
        for (String productId : products) {
            int tokenAmount = getTokenAmountForProduct(productId);
            if (tokenAmount > 0) {
                ToyControlGame.addTokens(context, tokenAmount);
                Log.d(TAG, "Granted " + tokenAmount + " tokens for " + productId);
                if (listener != null) listener.onTokensPurchased(tokenAmount);
            }
        }
    }

    private int getTokenAmountForProduct(String productId) {
        for (int i = 0; i < PRODUCT_IDS.length; i++) {
            if (PRODUCT_IDS[i].equals(productId)) return TOKEN_AMOUNTS[i];
        }
        return 0;
    }

    public List<ProductDetails> getProducts() {
        return productDetailsList;
    }

    public void destroy() {
        if (billingClient != null) {
            billingClient.endConnection();
        }
    }
}
