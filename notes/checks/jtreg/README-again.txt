
Seen: jdk_-only-again.tsv holds the four tests run again with jarsigner and the fixed image (7a98e7a7f7c5, lib/modules anew).
hotspot_jtreg_runtime-2-16 and -3-16 are of the released program 3ccfc12f94be, the others of 7a98e7a7f7c5. GetPackageBootLoaderChildLayer failed once under load (FileNotFoundException at attach) and passed 3 of 3 alone.
