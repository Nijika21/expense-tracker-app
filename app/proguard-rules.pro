# SQLCipher loads its native layer via JNI; R8 must not rename the bridge.
-keep class net.zetetic.database.** { *; }
-keep class net.sqlcipher.** { *; }

# Keep @Serializable DTOs and generated serializers for backup and security stores.
-keepattributes *Annotation*, InnerClasses
-keep class com.nijika21.yourmoney.domain.backup.** { *; }
-keep class com.nijika21.yourmoney.domain.backup.**$* { *; }
-keep class com.nijika21.yourmoney.data.security.SecurityRecord { *; }
-keep class com.nijika21.yourmoney.data.security.SecurityRecord$* { *; }
-keep class com.nijika21.yourmoney.data.security.RecoveryPair { *; }
-keep class com.nijika21.yourmoney.data.security.RecoveryPair$* { *; }

# Keep Glance ActionCallback implementations instantiated via reflection.
-keep class * implements androidx.glance.appwidget.action.ActionCallback { <init>(); }
