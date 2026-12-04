#!/usr/bin/perl
# (1.86) Regex literals that Android's ICU engine rejects but the JVM accepts, so unit tests
# pass and the app crashes (1.85.3: a bare } in Songs). Flags a bare { or } that is not a
# quantifier ({2}, {1,3}), an escape (\{, \p{L}) or inside a character class ([^{}]).
use strict; use warnings;
my $n = 0;
for my $file (@ARGV) {
  open(my $fh, '<', $file) or next;
  my $line = 0;
  while (my $l = <$fh>) {
    $line++;
    while ($l =~ /Regex\(\s*(?:"""(.*?)"""|"((?:[^"\\]|\\.)*)")/g) {
      my $s = defined $1 ? $1 : do { (my $t = $2) =~ s/\\\\/\\/g; $t };
      my $raw = $s;
      $s =~ s/\$\{[^}]*\}//g;          # Kotlin string templates
      $s =~ s/\\[pPNx]\{[^}]*\}/E/g;   # \p{L}, \x{41} and the like
      $s =~ s/\\./E/g;                 # escapes, \{ included
      $s =~ s/\[\^?\]?[^\]]*\]/C/g;    # character classes
      $s =~ s/\{\d+(,\d*)?\}/Q/g;      # quantifiers
      if ($s =~ /[{}]/) { print "::error file=$file,line=${line}::A bare { or } in a regex: Android rejects it. Escape it: $raw\n"; $n++; }
    }
  }
}
print "android_regex: $n\n";
exit($n > 0 ? 1 : 0);
