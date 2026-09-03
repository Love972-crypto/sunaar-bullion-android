-keepattributes Signature,InnerClasses,EnclosingMethod
-dontwarn org.conscrypt.**

# Room creates the generated WorkManager database via reflection. R8 keeps the
# class name through Room's consumer rule, but can otherwise remove its no-arg
# constructor in a minified release build.
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}
