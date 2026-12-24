# AdMob & Google Play Services
-keep class com.google.android.gms.ads.** { *; }
-keep class com.google.android.ump.** { *; }
-keep class com.google.ads.** { *; }
-dontwarn com.google.android.gms.**
-dontwarn com.google.android.ump.**

# Keep our data classes and FileProvider
-keep class com.frostcoregames.shiftpay.domain.** { *; }
-keep class androidx.core.content.FileProvider { *; }

# Firebase
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
