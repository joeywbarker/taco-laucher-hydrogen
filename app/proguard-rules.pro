# Keep line numbers and source file names for Play Console crash symbolication.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Keep enum entries used by Settings/Backup serialization.
-keepclassmembers enum com.pockettaco.salsa.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
