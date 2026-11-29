# Error Prone annotations are compile-time metadata; javax.lang.model is not
# part of Android runtime. The benchmark APK does not execute compiler APIs.
-dontwarn javax.lang.model.element.Modifier
