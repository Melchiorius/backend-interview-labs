# Q24b — exact locally executed adapted probes

Extract the following fenced Java sources including LF into Q24b.java and Q24bProp.java. Raw blob hashes: 1fdd54fd13d357be0e6ec62594d56f5214a12a78 / 6369d51d1128e0b1f3be07a588e63aacbba19ab6. The two property files are documented in the report.

## Q24b.java

```java
import java.io.*;
import java.math.*;
import java.nio.*;
import java.nio.charset.*;
import java.text.*;
import java.time.*;
import java.time.chrono.*;
import java.time.format.*;
import java.time.temporal.*;
import java.util.*;
public class Q24b {
    static int checks;
    static void eq(Object expected,Object actual) {
        if (!Objects.equals(expected,actual)) throw new AssertionError("expected="+expected+" actual="+actual);
        checks++;
    }
    interface Task {void run() throws Exception;}
    static void fails(Class<? extends Throwable> expected, Task task) {
        Throwable actual=null;
        try {task.run();} catch(Exception e) {actual=e;}
        eq(expected,actual==null?null:actual.getClass());
    }
    public static void main(String[] args) throws Exception {
        var f=new DecimalFormat("0",DecimalFormatSymbols.getInstance(Locale.US));
        f.setRoundingMode(RoundingMode.HALF_EVEN); eq("2",f.format(2.5)); eq("-2",f.format(-2.5));
        f.setRoundingMode(RoundingMode.HALF_UP); eq("3",f.format(2.5)); eq("-3",f.format(-2.5));
        var integer=NumberFormat.getIntegerInstance(Locale.US); var pos=new ParsePosition(0);
        eq("68",integer.format(67.8)); eq(67L,integer.parse("67.8",pos)); eq(2,pos.getIndex());
        LocalDate day=LocalDate.of(2024,3,30); var df=DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG);
        eq("March 30, 2024",df.withLocale(Locale.US).format(day)); eq("30. März 2024",df.withLocale(Locale.GERMANY).format(day));
        Instant t=Instant.parse("2024-03-30T23:34:56Z"); var local=DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm",Locale.US);
        fails(UnsupportedTemporalTypeException.class,()->local.format(t));
        var berlin=ZoneId.of("Europe/Berlin"); eq("2024-03-31 00:34",local.withZone(berlin).format(t)); eq(t,t.atZone(berlin).toInstant()); eq(null,local.getZone());
        var th=Locale.forLanguageTag("th-TH-u-ca-buddhist-nu-thai"); var date=DateTimeFormatter.ofPattern("uuuu-MM-dd",Locale.US);
        eq("2024-03-30",date.withLocale(th).format(day)); eq("๒๕๖๗-๐๓-๓๐",date.localizedBy(th).format(day)); eq(ThaiBuddhistChronology.INSTANCE,date.localizedBy(th).getChronology()); eq(Locale.US,date.getLocale());
        eq("title","TITLE".toLowerCase(Locale.ROOT)); eq("tıtle","TITLE".toLowerCase(Locale.forLanguageTag("tr-TR")));
        Locale.setDefault(Locale.GERMANY); ResourceBundle.clearCache(); var rb=ResourceBundle.getBundle("Msg",Locale.FRANCE);
        eq(Locale.GERMAN,rb.getLocale()); eq("de",rb.getString("k")); eq("base",rb.getString("root"));
        ResourceBundle.clearCache(); var no=ResourceBundle.getBundle("Msg",Locale.FRANCE,ResourceBundle.Control.getNoFallbackControl(ResourceBundle.Control.FORMAT_PROPERTIES)); eq(Locale.ROOT,no.getLocale()); eq("base",no.getString("root"));
        fails(MissingResourceException.class,()->rb.getString("missing")); fails(MissingResourceException.class,()->ResourceBundle.getBundle("AbsentQ24b",Locale.FRANCE));
        var obj=new ListResourceBundle(){protected Object[][] getContents(){return new Object[][]{{"num",67}};}}; fails(ClassCastException.class,()->obj.getString("num"));
        eq("c3a9",HexFormat.of().formatHex("é".getBytes(StandardCharsets.UTF_8))); eq("00e9",HexFormat.of().formatHex("é".getBytes(StandardCharsets.UTF_16BE)));
        String broken="\ud800"; eq("3f",HexFormat.of().formatHex(broken.getBytes(StandardCharsets.UTF_8)));
        fails(MalformedInputException.class,()->StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT).encode(CharBuffer.wrap(broken)));
        fails(MalformedInputException.class,()->StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(new byte[]{(byte)0xe9})));
        fails(UnmappableCharacterException.class,()->StandardCharsets.US_ASCII.newEncoder().onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap("é")));
        var col=Collator.getInstance(Locale.GERMANY); col.setStrength(Collator.PRIMARY); col.setDecomposition(Collator.CANONICAL_DECOMPOSITION);
        eq(0,col.compare("a","ä")); eq(false,"a".equals("ä")); eq(0,col.getCollationKey("a").compareTo(col.getCollationKey("ä")));
        var set=new TreeSet<String>(col); eq(true,set.add("a")); eq(false,set.add("ä")); var tertiary=(Collator)col.clone(); tertiary.setStrength(Collator.TERTIARY); eq(true,tertiary.compare("a","ä")!=0);
        eq("en-US",Locale.forLanguageTag("en-US-abc").toLanguageTag()); fails(IllformedLocaleException.class,()->new Locale.Builder().setLanguageTag("en-US-abc"));
        eq("{0} / '67'",new MessageFormat("'{0}' / ''{0}''",Locale.US).format(new Object[]{67})); eq("67,25",new MessageFormat("{0,number}",Locale.GERMANY).format(new Object[]{67.25})); eq("{1}",new MessageFormat("{0}",Locale.US).format(new Object[]{"{1}"}));
        var currency=NumberFormat.getCurrencyInstance(Locale.US); eq(2,currency.getMinimumFractionDigits()); eq(2,currency.getMaximumFractionDigits()); currency.setCurrency(Currency.getInstance("JPY")); eq(2,currency.getMinimumFractionDigits()); eq(2,currency.getMaximumFractionDigits()); eq("¥67.25",currency.format(new BigDecimal("67.25")));
        eq("67%",NumberFormat.getPercentInstance(Locale.US).format(.67)); eq("12K",NumberFormat.getCompactNumberInstance(Locale.US,NumberFormat.Style.SHORT).format(12345));
        System.out.println("PASS checks="+checks);
    }
}
```

## Q24bProp.java

```java
import java.io.*;
import java.nio.charset.*;
import java.util.*;
public class Q24bProp {
    static String decode(byte[] b) throws IOException {return new PropertyResourceBundle(new ByteArrayInputStream(b)).getString("k");}
    static void eq(Object x,Object y){if(!Objects.equals(x,y))throw new AssertionError(x+" != "+y);}
    public static void main(String[] args) throws Exception {
        byte[] utf=HexFormat.of().parseHex("6b3dc3a90a"), latin=HexFormat.of().parseHex("6b3de90a");
        String mode=System.getProperty("java.util.PropertyResourceBundle.encoding", "default");
        String expectedUtf=mode.equals("ISO-8859-1")?"Ã©":"é";
        eq(expectedUtf,decode(utf));
        if(mode.equals("UTF-8")) {Exception error=null;try{decode(latin);}catch(IOException e){error=e;}eq(MalformedInputException.class,error==null?null:error.getClass());}
        else eq("é",decode(latin));
        eq("é",new PropertyResourceBundle(new StringReader("k=é\n")).getString("k"));
        System.setProperty("java.util.PropertyResourceBundle.encoding", mode.equals("ISO-8859-1")?"UTF-8":"ISO-8859-1");
        eq(expectedUtf,decode(utf));
        System.out.println("PASS "+mode+" checks=4");
    }
}
```
