# Q13 own adapted positive sources (audit evidence only)

Exact LF source text, UTF-8. All three Git hashes match actually executed local files. See [transcript](Q13-A13-probes.md) for flags and actual outputs, including separate en_US/tr_TR LocaleQ runs. Copy each fence to its named .java file. Bad reductions demonstrate violations and print local observations, not guaranteed results; shared supplier is tested only by direct calls. These are not new teaching files or a CI source set.

## StreamsQ.java

Git blob: `f03c8a1a35dac632866ff5012713a8d6ce8dab3c`.

```java
import java.io.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.*;
class StreamsQ {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void expect(Class<? extends RuntimeException> type,Runnable r){try{r.run();throw new AssertionError("expected "+type);}catch(RuntimeException e){if(!type.isInstance(e))throw e;}}
 static Function<Integer,Integer> factory(int[] c){c[0]++;return x->{c[1]++;return x*2;};}
 record Item(int key,String label){public boolean equals(Object o){return o instanceof Item i&&key==i.key;}public int hashCode(){return key;}}
 static String read(String s) throws IOException{if(s.isEmpty())throw new IOException("empty");return s;}
 public static void main(String[] args){
  int[] a={67,68};check(Stream.of(a).count()==1&&Arrays.stream(a).count()==2&&Stream.of((String)null).count()==1&&Stream.ofNullable(null).count()==0);check(Stream.iterate(1,x->x<4,x->x+1).toList().equals(List.of(1,2,3)));check(Stream.iterate(1,x->false,x->x+1).count()==0);check(Stream.iterate(1,x->x+1).spliterator().hasCharacteristics(Spliterator.ORDERED));check(!Stream.generate(()->67).spliterator().hasCharacteristics(Spliterator.ORDERED));System.out.println("N01=factories,finite iterate,order");
  int[] c={0,0};var p=Stream.of(67,68).map(factory(c));check(Arrays.equals(c,new int[]{1,0}));var it=p.iterator();check(Arrays.equals(c,new int[]{1,0}));check(it.next()==134&&Arrays.equals(c,new int[]{1,1}));var sp=Stream.of(67).map(x->x+1).spliterator();check(sp.tryAdvance(x->check(x==68)));System.out.println("N02=factory eager; iterator lazy; spliterator");
  Predicate<Number> pred=x->x.intValue()>67;Function<Number,String> fmt=x->"v"+x;check(Stream.of(67,68).filter(pred).<CharSequence>map(fmt).toList().equals(List.of("v68")));System.out.println("N03=[v68]");
  check(Stream.of(0,67).flatMap(x->x==0?null:Stream.of(x)).toList().equals(List.of(67)));check(Stream.of(1).flatMap(x->Stream.of((Integer)null)).toList().equals(Arrays.asList((Integer)null)));expect(NullPointerException.class,()->Stream.of(1).flatMap(null));var log=new ArrayList<String>();try(var outer=Stream.of(1,2).onClose(()->log.add("outer"))){check(outer.flatMap(x->{log.add("create"+x);return Stream.of(x,x+10).onClose(()->log.add("close"+x));}).findFirst().equals(Optional.of(1)));check(log.equals(List.of("create1","close1")));}check(log.equals(List.of("create1","close1","outer")));System.out.println("N05="+log);
  check(Stream.of(new Item(1,"first"),new Item(1,"second"),new Item(2,"other")).distinct().map(Item::label).toList().equals(List.of("first","other")));check(Stream.of("bb","a","aa").sorted(Comparator.comparingInt(String::length)).toList().equals(List.of("a","bb","aa")));expect(ClassCastException.class,()->Stream.of(new Object(),new Object()).sorted().toList());System.out.println("N06=stable distinct,sort; CCE");
  expect(IllegalArgumentException.class,()->Stream.of(67).skip(-1));expect(IllegalArgumentException.class,()->Stream.of(67).limit(-1));check(Stream.of(67).limit(0).toList().isEmpty());check(Stream.of(67).skip(0).toList().equals(List.of(67)));int[] calls={0};long n=Stream.of(67,68).map(x->{calls[0]++;return x;}).skip(1).count();check(n==1);System.out.println("N07=count="+n+",calls="+calls[0]);
  var source=Stream.of(67);var child=source.map(x->x+1);expect(IllegalStateException.class,()->source.filter(x->true));check(child.toList().equals(List.of(68)));var closed=Stream.of(67);closed.close();expect(IllegalStateException.class,closed::count);var mode=Stream.of(67);System.out.println("N08=branch/closed ISE; receiver="+(mode==mode.sequential())+","+(mode==mode.parallel()));mode.close();check(Stream.of(67).count()==1&&Stream.of(67).toList().equals(List.of(67)));
  List<Integer> fixed=Stream.of(67).toList();expect(UnsupportedOperationException.class,()->fixed.set(0,68));expect(UnsupportedOperationException.class,()->fixed.addAll(List.of()));expect(UnsupportedOperationException.class,()->fixed.removeIf(x->false));var arr=Arrays.asList(67);arr.set(0,68);expect(UnsupportedOperationException.class,()->arr.add(69));var builder=new StringBuilder("67");var bs=Stream.of(builder).toList();builder.append(68);check(bs.getFirst().toString().equals("6768"));System.out.println("N09=3 UOE; fixed-size set="+arr+"; element="+bs);
  List<Number> widened=Stream.of(67).collect(Collectors.toList());List<Number> witness=Stream.<Number>of(67).toList();check(widened.equals(witness));check(Stream.of((String)null).toList().equals(Arrays.asList((String)null)));expect(NullPointerException.class,()->Stream.of((String)null).collect(Collectors.toUnmodifiableList()));System.out.println("N10="+widened+","+witness+"; null contrast");
  int wrapped=IntStream.of(Integer.MAX_VALUE,1).sum();long wide=IntStream.of(Integer.MAX_VALUE,1).asLongStream().sum();check(wrapped==Integer.MIN_VALUE&&wide==2147483648L);var st=IntStream.empty().summaryStatistics();check(st.getCount()==0&&st.getSum()==0&&st.getMin()==Integer.MAX_VALUE&&st.getMax()==Integer.MIN_VALUE&&st.getAverage()==0&&IntStream.empty().average().isEmpty()&&IntStream.empty().sum()==0);expect(NullPointerException.class,()->Stream.of((Integer)null).mapToInt(Integer::intValue).sum());check(IntStream.of(67).mapToObj(x->"v"+x).toList().equals(List.of("v67"))&&IntStream.of(67).mapToLong(x->x+1L).sum()==68L&&IntStream.of(67).asDoubleStream().sum()==67.0);System.out.println("N11="+wrapped+","+wide+"; empty stats,unbox");
  check(Stream.of(1,2).unordered().takeWhile(x->x<5).count()==2&&Stream.of(1,2).unordered().dropWhile(x->x<5).count()==0&&Stream.of(8,9).unordered().takeWhile(x->x<5).count()==0&&Stream.of(8,9).unordered().dropWhile(x->x<5).count()==2);var take=Stream.of(1,8,2).unordered().takeWhile(x->x<5).toList();var drop=Stream.of(1,8,2).unordered().dropWhile(x->x<5).toList();check(List.of(1,2).containsAll(take)&&drop.contains(8)&&List.of(1,8,2).containsAll(drop));System.out.println("N12=mixed "+take+","+drop);
  var words=List.of("a,b","c").stream().<String>mapMulti((s,out)->{for(String w:s.split(","))out.accept(w);}).toList();List<String> typed=List.of("a,b","c").stream().mapMulti((String s,Consumer<String> out)->{for(String w:s.split(","))out.accept(w);}).toList();check(words.equals(List.of("a","b","c"))&&typed.equals(words));System.out.println("N13="+words);
  ArrayList<Integer> ints=IntStream.of(67,68).collect(ArrayList<Integer>::new,ArrayList::add,ArrayList::addAll);check(ints.equals(List.of(67,68)));System.out.println("N14="+ints);
  expect(NullPointerException.class,()->Stream.of((String)null).findFirst());expect(NullPointerException.class,()->Stream.of((String)null).findAny());check(!Stream.empty().anyMatch(x->true)&&Stream.empty().allMatch(x->false)&&Stream.empty().noneMatch(x->true));System.out.println("N15=selected null NPE; empty matches");
  var throwing=Stream.of("").map(s->{try{return read(s);}catch(IOException e){throw new UncheckedIOException(e);}});try{throwing.toList();throw new AssertionError();}catch(UncheckedIOException e){check(e.getCause().getMessage().equals("empty"));}System.out.println("ST31=deferred wrapped IOException");
 }
}
```

## LocaleQ.java

Git blob: `e786cd3a68fa6609280096329ee20381e5f6269f`.

```java
import java.util.*;
import java.nio.charset.StandardCharsets;
class LocaleQ {
 public static void main(String[] args){Locale l=Locale.getDefault();if(!l.getLanguage().equals(args[0])||!l.getCountry().equals(args[1])||!System.out.charset().equals(StandardCharsets.UTF_8))throw new AssertionError(l);var old=List.of("Al","Boris","Vi").stream().filter(s->s.length()>2).map(String::toUpperCase).toList();var fixed=List.of("Al","Boris","Vi").stream().filter(s->s.length()>2).map(s->s.toUpperCase(Locale.ROOT)).toList();if(!fixed.equals(List.of("BORIS"))||!old.equals(List.of(args[0].equals("tr")?"BORİS":"BORIS")))throw new AssertionError();System.out.printf("%s old=%s U+%04X root=%s U+%04X%n",l,old,old.getFirst().codePointAt(3),fixed,fixed.getFirst().codePointAt(3));}
}
```

## AdvancedQ.java

Git blob: `fce8a7e1852529701a7055c3d2ec7a10be2dca35`.

```java
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.stream.*;
class AdvancedQ {
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void expect(Class<? extends RuntimeException> type,Runnable r){try{r.run();throw new AssertionError("expected "+type);}catch(RuntimeException e){if(!type.isInstance(e))throw e;}}
 static class Disabled extends RuntimeException {private static final long serialVersionUID=1L; Disabled(){super("disabled",null,false,true);}}
 static void fail(Throwable t){if(t instanceof RuntimeException r)throw r;if(t instanceof Error e)throw e;throw new AssertionError(t);}
 static void closeCase(String label,Throwable first,Throwable second,Throwable... suppressed){var events=new ArrayList<Integer>();var s=Stream.of(1).onClose(()->{events.add(1);fail(first);}).onClose(()->{events.add(2);fail(second);}).onClose(()->events.add(3));check(s.count()==1&&events.isEmpty());try{s.close();throw new AssertionError();}catch(RuntimeException|Error e){check(e==first&&e.getCause()==null&&Arrays.equals(e.getSuppressed(),suppressed)&&events.equals(List.of(1,2,3)));}s.close();check(events.equals(List.of(1,2,3)));System.out.println("N28="+label+",supp="+suppressed.length+",events="+events);}
 public static void main(String[] args){
  int seq=Stream.of(1,2,3).reduce(10,Integer::sum),par=Stream.of(1,2,3).parallel().reduce(10,Integer::sum),sub=Stream.of(1,2,3).reduce(0,(a,b)->a-b),subp=Stream.of(1,2,3).parallel().reduce(0,(a,b)->a-b);double a=1e16,b=-1e16,c=1;check(seq==16&&sub==-6&&Stream.<Integer>empty().reduce(67,Integer::sum)==67&&Stream.of(1,2,3).parallel().reduce(0,Integer::sum)==6);expect(NullPointerException.class,()->Stream.of(1,2).reduce((u,t)->null));check((a+b)+c==1&&a+(b+c)==0);System.out.println("N16="+seq+","+par+"; "+sub+","+subp+"; "+((a+b)+c)+","+(a+(b+c)));
  int length=Stream.of("a","bb","ccc").reduce(0,(u,t)->u+t.length(),Math::max),lengthP=Stream.of("a","bb","ccc").parallel().reduce(0,(u,t)->u+t.length(),Math::max);check(length==6&&Stream.of("a","bb","ccc").parallel().reduce(0,(u,t)->u+t.length(),Integer::sum)==6&&Math.max(2,3)!=2+3);System.out.println("N17="+length+","+lengthP);
  Supplier<ArrayList<Integer>> fresh=ArrayList::new;var shared=new ArrayList<Integer>();Supplier<ArrayList<Integer>> bad=()->shared;check(fresh.get()!=fresh.get()&&bad.get()==bad.get());var good=Stream.of(1,2,3,4).parallel().collect(ArrayList<Integer>::new,ArrayList::add,ArrayList::addAll);var wrong=Stream.of(1,2,3,4).parallel().collect(ArrayList<Integer>::new,ArrayList::add,(left,right)->right.addAll(left));check(good.equals(List.of(1,2,3,4)));System.out.println("N18=fresh; good="+good+",wrong="+wrong);
  Collector<String,StringBuilder,String> fin=Collector.of(StringBuilder::new,StringBuilder::append,(left,right)->left.append(right),StringBuilder::toString);check(Stream.of("a","b","c").parallel().collect(fin).equals("abc")&&!fin.characteristics().contains(Collector.Characteristics.IDENTITY_FINISH)&&!fin.characteristics().contains(Collector.Characteristics.CONCURRENT));System.out.println("N19=abc; finisher required");
  expect(IllegalStateException.class,()->Stream.of("a","a").collect(Collectors.toMap(x->x,String::length)));var concat=Stream.of("a","b","c").parallel().collect(Collectors.toMap(x->67,x->x,String::concat));check(concat.equals(Map.of(67,"abc")));var remove=Stream.of("a","b").collect(Collectors.toMap(x->67,x->x,(x,y)->null));check(remove.isEmpty());var tree=Stream.of("a","A").collect(Collectors.toMap(x->x,x->1,Integer::sum,()->new TreeMap<>(String.CASE_INSENSITIVE_ORDER)));check(tree.size()==1&&tree.get("a")==2&&!"a".equals("A"));System.out.println("N20="+concat+","+remove+","+tree);
  var nullKey=Stream.of("x").collect(Collectors.toMap(x->(String)null,x->67));check(nullKey.get(null)==67);expect(NullPointerException.class,()->Stream.of("x").collect(Collectors.toMap(x->x,x->(Integer)null)));expect(NullPointerException.class,()->Stream.of("x").collect(Collectors.toMap(x->x,x->(Integer)null,Integer::sum,HashMap::new)));expect(NullPointerException.class,()->Stream.of("x").collect(Collectors.toUnmodifiableMap(x->(String)null,x->67)));expect(NullPointerException.class,()->Stream.of("x").collect(Collectors.toUnmodifiableMap(x->x,x->(Integer)null)));expect(NullPointerException.class,()->Stream.of("x").collect(Collectors.toUnmodifiableMap(x->(String)null,x->67,Integer::sum)));expect(NullPointerException.class,()->Stream.of("x").collect(Collectors.toUnmodifiableMap(x->x,x->(Integer)null,Integer::sum)));System.out.println("N21=null key observed; 6 NPE");
  var parts=Stream.<Integer>empty().collect(Collectors.partitioningBy(x->x%2==0));var counts=Stream.<Integer>empty().collect(Collectors.partitioningBy(x->x%2==0,Collectors.counting()));check(parts.equals(Map.of(false,List.of(),true,List.of()))&&counts.equals(Map.of(false,0L,true,0L)));var downstream=Stream.of("a","bb").collect(Collectors.groupingBy(String::length,Collectors.filtering(x->x.length()>1,Collectors.toList())));var upstream=Stream.of("a","bb").filter(x->x.length()>1).collect(Collectors.groupingBy(String::length));check(downstream.equals(Map.of(1,List.of(),2,List.of("bb")))&&upstream.equals(Map.of(2,List.of("bb"))));expect(NullPointerException.class,()->Stream.of(1).collect(Collectors.groupingBy(x->(String)null)));System.out.println("N22=empty both; downstream key retained; null classifier NPE");
  var collector=Collectors.groupingByConcurrent((Integer x)->x%2);var groups=IntStream.range(0,100).boxed().parallel().collect(collector);check(collector.characteristics().containsAll(Set.of(Collector.Characteristics.CONCURRENT,Collector.Characteristics.UNORDERED))&&groups.get(0).size()==50&&groups.get(1).size()==50);System.out.println("N23=50,50; concurrent/unordered");
  var ordered=new ArrayList<Integer>();IntStream.range(0,5).parallel().forEachOrdered(ordered::add);check(ordered.equals(List.of(0,1,2,3,4)));System.out.println("N24="+ordered);
  var mode=Stream.of(1,2).parallel().map(x->x).sequential();check(!mode.isParallel()&&mode.toList().equals(List.of(1,2)));var mode2=Stream.of(1,2).sequential().map(x->x).parallel();check(mode2.isParallel()&&mode2.toList().equals(List.of(1,2)));System.out.println("N25=last mode");
  var late=new ArrayList<>(List.of(1,2));var ls=late.stream();late.add(67);var early=new CopyOnWriteArrayList<>(List.of(1,2));var es=early.stream();early.add(67);check(ls.toList().equals(List.of(1,2,67))&&es.toList().equals(List.of(1,2)));System.out.println("N26=late vs snapshot");
  var s=List.of(1,2,3,4).spliterator();var split=s.trySplit();check(split!=null&&s.estimateSize()==2&&split.estimateSize()==2&&s.hasCharacteristics(Spliterator.SIZED|Spliterator.SUBSIZED)&&split.hasCharacteristics(Spliterator.SIZED|Spliterator.SUBSIZED));long filtered=List.of(1,2,3,4).stream().filter(x->x>2).spliterator().getExactSizeIfKnown();check(filtered==-1);System.out.println("N27=2,2; filter="+filtered);
  var first=new IllegalStateException("first");var second=new IllegalArgumentException("second");closeCase("distinct",first,second,second);var same=new IllegalStateException("same");closeCase("same",same,same);closeCase("disabled",new Disabled(),new IllegalStateException());var err=new AssertionError("later");closeCase("later Error",new IllegalStateException(),err,err);var errFirst=new AssertionError("first");var later=new IllegalStateException();closeCase("first Error",errFirst,later,later);var sharedError=new IllegalStateException("twr");AutoCloseable twr=()->{throw sharedError;};try(twr){throw sharedError;}catch(IllegalArgumentException e){check(e.getCause()==sharedError&&e.getSuppressed().length==0&&sharedError.getSuppressed().length==0);}catch(Exception e){throw new AssertionError(e);}System.out.println("N28=TWR self IAE");
  var part=Stream.of(1,2,3,4).collect(Collectors.partitioningBy(x->x%2==0));check(part.equals(Map.of(false,List.of(1,3),true,List.of(2,4))));check(new TreeMap<>(part).toString().equals("{false=[1, 3], true=[2, 4]}"));int[] peek={0};long count=Stream.of(1,2,3).peek(x->peek[0]++).count();check(count==3);System.out.println("N29="+new TreeMap<>(part)+"; count="+count+",peek="+peek[0]);
 }
}
```
