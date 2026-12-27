# Release shrinking stays on. Names are kept so crash frames remain readable.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
-keep class dev.heems.labdeck.** { *; }
-keep class io.sentry.** { *; }
-keep class com.google.crypto.tink.** { *; }
-keep class org.bouncycastle.crypto.generators.Argon2BytesGenerator { *; }
-keep class org.bouncycastle.crypto.params.Argon2Parameters { *; }
