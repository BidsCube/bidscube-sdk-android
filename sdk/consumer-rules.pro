# Keep only the Javascript bridge methods the playable creative calls by name.
-keepclassmembers class com.bidscube.sdk.view.PlayableWebView$PlayableBridge {
    @android.webkit.JavascriptInterface <methods>;
}
