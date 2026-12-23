# Règles ProGuard / R8 pour DroidServer Pro

# Apache MINA SSHD
-keep class org.apache.sshd.** { *; }
-dontwarn org.apache.sshd.**
-dontwarn javax.naming.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn org.ietf.jgss.**
-keep class net.i2p.crypto.eddsa.** { *; }
-dontwarn net.i2p.crypto.**
-keep class javax.management.** { *; }

# Apache FtpServer & Mina Core
-keep class org.apache.ftpserver.** { *; }
-keep class org.apache.mina.** { *; }
-dontwarn org.apache.ftpserver.**
-dontwarn org.apache.mina.**
-dontwarn org.springframework.**

# BouncyCastle
-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**

# SLF4J
-keep class org.slf4j.** { *; }
-dontwarn org.slf4j.**

# ZXing QR Code
-keep class com.google.zxing.qrcode.** { *; }
-dontwarn com.google.zxing.**

# Hilt / Jetpack
-keepclassmembers class * {
    @javax.inject.Inject <init>(...);
}

# Annotations optionnelles (ErrorProne) référencées par Tink / AndroidX Security
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
