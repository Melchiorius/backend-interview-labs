# Q24a — exact own adapted Java source

Extract fenced content including final LF as Q24a.java. Git blob 154e57f79a764e16af603fcc5553de959aa34042; SHA256 34e431ee82f16de758b278ca3e3ba287e004b13bf5b8e640ac5bec3519d8c8ec.

```java
import java.math.*;
import java.text.*;
import java.util.*;
import java.time.format.*;
public class Q24a {
    static int checks;
    static void eq(Object expected,Object actual) {
        if (!Objects.equals(expected,actual)) throw new AssertionError("expected="+expected+" actual="+actual);
        checks++;
    }
    public static void main(String[] args) throws Exception {
        Locale sr=Locale.forLanguageTag("sr-Latn-RS");
        eq("sr-Latn-RS",sr.toLanguageTag()); eq("sr",sr.getLanguage()); eq("Latn",sr.getScript()); eq("RS",sr.getCountry());
        eq("en-US-u-nu-latn",Locale.forLanguageTag("en-US-u-nu-latn").toLanguageTag());
        eq("٦٧٫٢٥",NumberFormat.getNumberInstance(Locale.forLanguageTag("en-US-u-nu-arab")).format(67.25));
        Locale.setDefault(Locale.forLanguageTag("tr-TR")); Locale.setDefault(Locale.Category.FORMAT,Locale.GERMANY); Locale.setDefault(Locale.Category.DISPLAY,Locale.US);
        eq("tr-TR",Locale.getDefault().toLanguageTag()); eq(Locale.GERMANY,Locale.getDefault(Locale.Category.FORMAT)); eq(Locale.US,Locale.getDefault(Locale.Category.DISPLAY));
        eq("67,25",NumberFormat.getNumberInstance().format(67.25)); eq("tıtle","TITLE".toLowerCase()); eq("German",Locale.GERMANY.getDisplayLanguage()); eq(Locale.GERMANY,DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).getLocale()); eq("German (Germany)",Locale.GERMANY.getDisplayName(Locale.ENGLISH));
        BigDecimal n=new BigDecimal("12345.67"); eq("12,345.67",NumberFormat.getNumberInstance(Locale.US).format(n)); eq("12.345,67",NumberFormat.getNumberInstance(Locale.GERMANY).format(n)); eq(new BigDecimal("12345.67"),n);
        var us=DecimalFormatSymbols.getInstance(Locale.US); var de=DecimalFormatSymbols.getInstance(Locale.GERMANY);
        eq(',',us.getGroupingSeparator()); eq('.',us.getDecimalSeparator()); eq('.',de.getGroupingSeparator()); eq(',',de.getDecimalSeparator()); eq('\u202f',DecimalFormatSymbols.getInstance(Locale.FRANCE).getGroupingSeparator());
        var a=new DecimalFormat("#,##0.00",de); var b=new DecimalFormat("0",de); b.applyLocalizedPattern("#.##0,00"); eq(a.toPattern(),b.toPattern()); eq("12.345,67",a.format(n)); eq(a.format(n),b.format(n));
        var f=new DecimalFormat("#,##0.00",us); f.setParseBigDecimal(true);
        eq(new BigDecimal("67.25"),f.parse("67.25")); eq(new BigDecimal("9007199254740993.25"),f.parse("9007199254740993.25")); eq(Double.NaN,f.parse(us.getNaN())); eq(Double.POSITIVE_INFINITY,f.parse(us.getInfinity())); eq(Double.NEGATIVE_INFINITY,f.parse("-"+us.getInfinity())); eq(BigDecimal.ZERO,f.parse("-0"));
        f.setParseBigDecimal(false); eq(67L,f.parse("67")); eq(67.25,f.parse("67.25")); eq(-0.0,f.parse("-0")); eq(9007199254740994d,f.parse("9007199254740993.25")); f.setParseIntegerOnly(true); eq(0L,f.parse("-0")); f.setParseIntegerOnly(false);
        f.setMaximumFractionDigits(3); f.setMinimumFractionDigits(2); f.setMaximumFractionDigits(1); eq(1,f.getMinimumFractionDigits()); eq(1,f.getMaximumFractionDigits()); f.setMinimumFractionDigits(4); eq(4,f.getMinimumFractionDigits()); eq(4,f.getMaximumFractionDigits()); f.setRoundingMode(RoundingMode.UNNECESSARY);
        try { f.format(new BigDecimal("67.12345")); throw new AssertionError("missing ArithmeticException"); } catch (ArithmeticException expected) {checks++;}
        var p=NumberFormat.getNumberInstance(Locale.US); var pos=new ParsePosition(0); eq(12345.67,p.parse("12,345.67junk",pos)); eq(9,pos.getIndex()); eq(13,"12,345.67junk".length());
        f.setParseBigDecimal(true); pos=new ParsePosition(0); eq(new BigDecimal("123"),f.parse("1,2,3",pos)); eq(5,pos.getIndex()); eq(-1,pos.getErrorIndex());
        pos=new ParsePosition(0); eq(new BigDecimal("67.25"),f.parse("67.25junk",pos)); eq(5,pos.getIndex()); eq(-1,pos.getErrorIndex());
        pos=new ParsePosition(0); eq(null,f.parse("x",pos)); eq(0,pos.getIndex()); eq(0,pos.getErrorIndex());
        try { f.parse("x"); throw new AssertionError("missing ParseException"); } catch(ParseException expected) {checks++;}
        eq(12345.67,NumberFormat.getNumberInstance(Locale.GERMANY).parse("12.345,67"));
        try {Double.parseDouble("12.345,67"); throw new AssertionError("missing NumberFormatException");} catch(NumberFormatException expected){checks++;}
        System.out.println("PASS checks="+checks);
    }
}
```
