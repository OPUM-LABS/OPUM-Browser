# App rules for R8 (release builds).
#
# Until 2026-11-21 every class of the app was kept whole (one -keep rule for the whole app package), so R8 could not drop
# any unused app code. Now the app code is shrunk and optimized like the libraries.
#
# Names are shortened too (obfuscation, 2026-11-29: Google Play wants at least 25%). Nothing stored depends on them:
# settings, backups, sync and passwords are written as JSON by hand (Gson only as a JSON tree, no Java serialization);
# what is looked up by name is kept below (JavaScript bridges, JNI) or by the manifest / the libraries' own rules.
# Crash reports stay readable with the mapping file of the release (in the AAB for Google Play; RELEASE.md).
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# JavaScript bridges (addJavascriptInterface): page scripts call these methods by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Native helpers (libmyutil: MainUtil, libopumadblock: UboEngine): JNI finds the methods by class and method name.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Objects passed through intents and saved state.
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

-dontwarn **

# JGit (bookmark sync over Git, 2026-11-28): its message texts are filled in by reflection, its transports register
# themselves, and it refers to desktop-only classes it never uses on Android
-keep class * extends org.eclipse.jgit.nls.TranslationBundle { *; }
-keep class org.eclipse.jgit.transport.Transport* { *; }
-dontwarn org.eclipse.jgit.**
-dontwarn org.slf4j.**
-dontwarn javax.management.**
-dontwarn org.ietf.jgss.**
-dontwarn com.jcraft.jsch.**

# The SSH client (ssh/, 2026-12-06): JSch creates its ciphers, key exchanges, signatures and keys by class name from
# its config (also the Bouncy Castle ones named in SshJsch), so R8 must keep them all
-keep class com.jcraft.jsch.** { *; }
-dontwarn org.bouncycastle.**
