# Q20 execution evidence (04)
Debian OpenJDK/javac21.0.12.1. Temporary /tmp/q20a, not full clone. Fifteen exact runner inputs Git SHA/mode verified against BASE tree; 10 Java bodies match G1 after two Theory comments removed, four fixtures exact G1. README separately read. verify.sh executable, others mode644. No protected files edited.
 
## Immutable replay
Two runs of bash verify.sh, env -u JAVA_TOOL_OPTIONS -u JDK_JAVA_OPTIONS -u _JAVA_OPTIONS, LC_ALL=C and C.utf8, TZ=Etc/UTC; exit0/stderr0, 110-byte marker SHA256 5f91b6bd3b9afb1b94c5e548c3ab807f48bd2eba65bbc05fd2e48989aa6601dd. Independently three strict javac --release 21 -encoding UTF-8 -Xlint:all -Werror -XDrawDiagnostics compilations, four separate JVMs (two classpath, two named module-path), compiler stdout/stderr0, JVM exit0/stderr0, cmp0:
| stdout | LF/bytes | SHA256 |
|---|---|---|
| AN |23/233|058d779f3773df4d3dc5200d0f14020db8230394342b98be3cec58c020fa91c1|
| RF |34/467|46d5e3693aaa375861cbcd0dbaf7700c5223dd1f768073831a24ed93903ccc5c|
| exports-only |3/47|0b97996683f6cf0d2bed7954d55cf05f0e005162d636a32b272475b4833109a6|
| qualified opens |3/26|aafdcc081b39266968505f1f909b0cf5a84ee57a5b8fee37c628444c110779a3|
Mutation opens/api/Vault.read return68 instead of67 in separate copy: exit1 diff JM01=67→68. Original inventory unchanged. Runner checks exits, stderr and four diffs, not internal Werror/encoding/hash/count/compiler stdout checks. Raw CI marker not raw63 output.
 
## Own AnnoQ
Exact source [AnnoQ](Q20-A20-anno-source.md), Java Git086e3af945c921aacbc2068f095a7af84da30489 SHA256 d6b1846cec82f2d41653b1fe9569f0b7dd291a3936983c6d63f9387416e2f55f. javac --release 21 -encoding UTF-8 -g -Xlint:all -Werror -XDrawDiagnostics -d out AnnoQ.java; java -cp out AnnoQ; javap -v -p -classpath out AnnoQ 'AnnoQ$D1' 'AnnoQ$Typed'; all exit0, compiler stdout/stderr empty, JVM/javap stderr empty. stdout12LF/429B SHA256 b364fc2fcaaa4d52908c6af8c17f8b826db47d1b45dda3d22b0fb4df634c8a9e; dump1701 lines SHA256 f79a20978686c28971a244a87a0f05bfdf5184f62a22c5e6f2e7f75baf875bf2.
```
data=67:true:true:67:0; hash formula OK
retention=true,false,false,false; normal parameter=true,false,true
dual=true:true; nested=true:false:true:true
Implicit:true:true:true:true
Explicit:true:true:false:false
Compact:true:true:true:true
Base:null:false:a,b:a,b:2
Child:null:false::a,b:2
Single:c:true:c:c:2
Empty:null:false::a,b:0
method=Base:true:Single:false; interface not inherited
SAM=68:68; SafeVarargs positive forms OK
```
javap L858–863 retention method LOCAL_VARIABLE UR/UC visible/invisible; L864–877 ordinary param DR/DC plus UR/UC; lambda L1399–1404 only type UR/UC METHOD_FORMAL_PARAMETER0, no DR/DC/US application. D1 L1570–1581 visible Live/Data, invisible Def/Bin, no Src application. Typed L1649–1666 dual field/type and nested FIELD paths [ARRAY,TYPE_ARGUMENT(0)] and [...,ARRAY]; L1687–1695 class UR and CLASS_TYPE_PARAMETER0, Def param1 invisible. These are applied attributes, not CP strings or universal compiler lowering.
 
## Own ReflectQ
[ReflectQ](Q20-A20-reflect-source.md), Java Git a4b63b6cf6468ae36a9309b9484b8c7c802aacdf SHA256 3e7187dc2571ecd53b6663e9de66dd9c97593e216144e08a40269c2fefee917e. Same strict compile incl -g; java -cp out ReflectQ; javap -v -p -classpath out RFChild 'ReflectQ$Generic'. exit0, no diagnostics; stdout18LF/723B SHA256 c59fe73b6d3de5fdab1fd222408ffeb495b9ba8dd91aba4086dd663010041b67; dump476 lines SHA256 dcead2f1c7239d8134b288aa373ea759a3ce7859cef13bbbf8bb0acc7cb1b75c.
```
class/types=OK
forName/init=OK; EIIE identity and NCDFE
lookup=bridge/covariant, exact tokens, array/interface boundaries
fields=6:7, widened67, static ignores receiver
access=per-object/reset/receivers/nestmates/final-write
invoke=unbox/widen, narrow rejects, packed varargs, result/receiver/cause
ctor=typed/inner/abstract/enum/cause
one:java.lang.Object:TypeVariable
array:java.lang.Object[]:GenericArrayType
list:java.util.List:ParameterizedType
wild:java.util.List:ParameterizedType
lower:java.util.Map:ParameterizedType
nestedArray:java.util.List[]:GenericArrayType
rawArray:int[]:Class
none:void:Class
wildcards=nested upper Number/lower Integer
record/sealed=order,empty,null,permit set
JDK encapsulation=false/IOE
```
Actual javap ACC_BRIDGE/ACC_SYNTHETIC and Generic Signature ()TT;, ()[TT;, ()Ljava/util/List<TT;>;, ()Ljava/util/List<+Ljava/lang/Number;>;, ()Ljava/util/Map<Ljava/lang/String;Ljava/util/List<-Ljava/lang/Integer;>;>;, ()[Ljava/util/List<Ljava/lang/String;>;. Exact exception helper outside catch validates class/identity. Nestmate test contextual, not exact historic RF_NEST source. Hidden-class final fields not tested.
 
## Auxiliary programs
[12 exact source versions](Q20-A20-aux-sources.md), verified Git blobs. Version+Client then only Version recompiled with strict flags; two fresh JVMs 67:67→68:67; client class hashes unchanged Client 81c4046ee2cb1ace06aa565b18073f62f627bae7138faff277f4979aebd9cabf, Fixed 5f32e0ac880389595d7c300bce220370837ecd11a9bd1938cc9420b3f4787f82, Read 7b161b0b2d9100d4d6fb18db08b184f302cba048e9f76f806b6b9ee874a77685. 
P exact article source: strict javac -proc:none -d classes P.java Mark.java, then -cp classes -processorpath classes -processor P -d out Input.java; both exit0 stderr0; first stdout0, second round=false:1:1 then round=true:0:0. javap -v -p Input shows no applied Mark; no JVM. Warn javac --release 21 -encoding UTF-8 -Xlint:all -XDrawDiagnostics -d out Warn.java (without Werror) exit0, four warning keys both has.been.deprecated and has.been.deprecated.for.removal, dep removal only, rem deprecation only, neither none. javadoc -quiet -Xdoclint:none -encoding UTF-8 -d html Shown.java Hidden.java Sample.java exit0 stdout/stderr0, Sample signature Shown SOURCE Documented present, Hidden RUNTIME absent. Names strict two versions without/with -parameters; JVM false:arg0:false:false and true:userId:false:false, MethodParameters only with flag (userId,args). Extra strict compile/run narrow target and reverse meta OK. 
22 fences manifest body FNV1a32 UTF16 final LF; contextual snippets with imports/harness, not claim literal standalone all Java fragments or every inline example. Two alternative module-info trees, exact shell commands separately; exact P and expected text. 52 isolated javac --release 21 -encoding UTF-8 -XDrawDiagnostics -d out filename (fresh dir each), all exit1 stdout0; 19 exact G1 +33 adapted. Manifest SHA256 555bb94cefe9ce8d49f67d4b48daaab277f2f56f2230eddc6e0b97725c7a0276; actual key list, not full stderr. EnumComputed/ClassComputed predicted specific keys vs actual expression.not.allowable.as.annotation.value, semantic rejection confirmed. No new defect or new P2. 
