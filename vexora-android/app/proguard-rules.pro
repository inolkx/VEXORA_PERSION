# The core (libbox) is written in Go and calls Java classes by name from native code.
-keep class io.nekohasekai.** { *; }
-keep class go.** { *; }
-dontwarn io.nekohasekai.**
-dontwarn go.**

# Our classes that the core calls back into, and the VPN service classes.
-keep class com.vexora.app.vpn.** { *; }

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions
-keep class kotlin.Metadata { *; }
