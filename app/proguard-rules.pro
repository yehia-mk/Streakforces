# Project-specific R8 rules for release builds (switched on in M8).
#
# Room, kotlinx.serialization (backup file and navigation routes), Navigation, DataStore and
# Compose ship their own rules inside their libraries. If a release build misbehaves where the
# debug build doesn't, add the missing -keep rule here and note why.

# Keep line numbers in crash reports, but hide the original source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Home-screen widget: Glance creates each ActionCallback (e.g. ToggleHabitAction, the widget's
# check button) by reflection with its no-argument constructor. Glance's own rule keeps the class
# name but not the constructor, so R8 removed it and every tick on the widget failed silently
# in 0.9.0 (NoSuchMethodException ... <init> []).
-keep class * implements androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
