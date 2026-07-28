# kotlinx.serialization keeps generated serializers referenced only by reflection-free lookup.
-keepclassmembers class dev.jodie.splitwatch.** {
    *** Companion;
}
-keepclasseswithmembers class dev.jodie.splitwatch.** {
    kotlinx.serialization.KSerializer serializer(...);
}
