# Project-specific R8 rules for release builds (switched on in M8).
#
# None are needed so far: Room, kotlinx.serialization (backup file and navigation routes),
# Navigation, DataStore and Compose all ship their own rules inside their libraries.
# If a release build misbehaves where the debug build doesn't, add the missing -keep rule here
# and note why.

# Keep line numbers in crash reports, but hide the original source file names.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
