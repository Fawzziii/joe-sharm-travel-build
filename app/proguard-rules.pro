# Firebase / Firestore model classes are filled reflectively.
-keep class com.joesharm.travel.Store$* { *; }
-keepclassmembers class com.joesharm.travel.** { <fields>; }
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn org.robolectric.**

# Trip photos are found by name through reflection on R.drawable (Store.Trip.res).
-keepclassmembers class **.R$drawable { public static int *; }

