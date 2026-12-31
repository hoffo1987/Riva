# The source is public and a stack trace in a report should be readable: shrink, never rename.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# Chaquopy adds the rules for its own classes. Manifest components come from the merged manifest,
# Media3 and RecyclerView from their packages.
