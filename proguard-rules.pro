# Waykeep rules for R8, applied together with proguard-android-optimize.txt.

# Custom preferences are instantiated by name from res/xml: PreferenceInflater resolves the
# class string with Class.forName, a reference R8 cannot see. Renaming or stripping these
# crashes Settings with "Couldn't find class ...". Covers ActivityTypePreference, LocalePreference,
# ResetDialogPreference and the bluetooth.* preferences.
-keep class com.waykeep.app.settings.** {
    <init>(android.content.Context);
    <init>(android.content.Context, android.util.AttributeSet);
}
