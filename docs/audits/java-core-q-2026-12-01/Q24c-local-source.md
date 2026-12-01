# Q24c — exact locally executed adapted Java source

Extract fenced Java including final LF as Q24c.java. Local Git blob 68548a86280a70d263b1f1ab79a161811a461a5b; SHA256 31abdced44ff6d11296cb72b240b2a8525fdfbe4a6bae61be87b9d0043735631.

```java
import java.io.*;
import java.util.*;
public class Q24c {
    static int checks;
    static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);checks++;}
    interface Task {void run() throws Exception;}
    static void fails(Class<? extends Exception> type,Task task)throws Exception{
        Exception actual=null;try{task.run();}catch(Exception e){actual=e;}eq(type,actual==null?null:actual.getClass());
    }
    static byte[] write(Object value)throws IOException{var b=new ByteArrayOutputStream();try(var o=new ObjectOutputStream(b)){o.writeObject(value);}return b.toByteArray();}
    static ObjectInputStream input(byte[] b)throws IOException{return new ObjectInputStream(new ByteArrayInputStream(b));}
    static Object read(byte[] b)throws Exception{try(var i=input(b)){return i.readObject();}}
    static class Parent {static int calls;int p=67;Parent(){calls++;}}
    static class Child extends Parent implements Serializable {
        @Serial private static final long serialVersionUID=67L;
        static int calls,initializers,global;int n=init();transient int t=67;transient boolean flag=true;transient String str="local";
        int init(){initializers++;return 11;}Child(){calls++;}
    }
    static class Node implements Serializable {@Serial private static final long serialVersionUID=67L;int n;Node next;Node(int n){this.n=n;}}
    static class Pair implements Serializable {@Serial private static final long serialVersionUID=67L;Node node;Pair(Node n){node=n;}}
    static class Box implements Serializable {@Serial private static final long serialVersionUID=67L;@SuppressWarnings("serial") Object value;Box(Object v){value=v;}}
    static class Canon implements Serializable {@Serial private static final long serialVersionUID=67L;static final Canon ONE=new Canon();@Serial private Object readResolve(){return ONE;}}
    static class Holder implements Serializable {@Serial private static final long serialVersionUID=67L;Rec rec;}
    record Rec(Holder holder) implements Serializable {static int calls;Rec{calls++;}}
    enum Kind {ACTIVE,OTHER}
    static class Custom implements Serializable {
        @Serial private static final long serialVersionUID=67L;
        static final List<String> trace=new ArrayList<>();int n;transient int extra;Custom(int n){this.n=n;}
        @Serial private void writeObject(ObjectOutputStream o)throws IOException{o.defaultWriteObject();o.writeInt(19);}
        @Serial private void readObject(ObjectInputStream i)throws IOException,ClassNotFoundException{
            i.defaultReadObject();extra=i.readInt();if(n!=67)throw new InvalidObjectException("n");trace.add("local");
            i.registerValidation(()->trace.add("low"),1);i.registerValidation(()->trace.add("high"),5);
        }
    }
    public static class Ext extends Parent implements Externalizable {
        @Serial private static final long serialVersionUID=67L;
        static int calls;int n;public Ext(){calls++;}
        public void writeExternal(ObjectOutput o)throws IOException{o.writeInt(n);o.writeInt(p);}
        public void readExternal(ObjectInput i)throws IOException{n=i.readInt();p=i.readInt();}
    }
    static class NoDefault {NoDefault(int x){}}
    static class BadChild extends NoDefault implements Serializable {@Serial private static final long serialVersionUID=67L;BadChild(){super(1);}}
    public static void main(String[] args)throws Exception{
        Child original=new Child();original.p=99;Child.global=1;byte[] child=write(original);Child.global=67;Child c=(Child)read(child);
        eq(2,Parent.calls);eq(1,Child.calls);eq(1,Child.initializers);eq(67,c.p);eq(11,c.n);eq(0,c.t);eq(false,c.flag);eq(null,c.str);eq(67,Child.global);
        eq(null,((Box)read(write(new Box(null)))).value);eq("ok",((Box)read(write(new Box("ok")))).value);fails(NotSerializableException.class,()->write(new Box(new Object())));
        Node a=new Node(1),z=new Node(2);a.next=z;z.next=a;Node copy=(Node)read(write(a));eq(true,copy!=a);eq(true,copy.next.next==copy);eq(2,copy.next.n);
        var b=new ByteArrayOutputStream();try(var o=new ObjectOutputStream(b)){o.writeObject(a);a.n=67;o.writeObject(a);o.reset();o.writeObject(a);}
        try(var i=input(b.toByteArray())){Node x=(Node)i.readObject(),y=(Node)i.readObject(),w=(Node)i.readObject();eq(true,x==y);eq(1,y.n);eq(true,x!=w);eq(67,w.n);}
        b=new ByteArrayOutputStream();Pair pair=new Pair(a);try(var o=new ObjectOutputStream(b)){o.writeUnshared(pair);o.writeUnshared(pair);}
        try(var i=input(b.toByteArray())){Pair x=(Pair)i.readUnshared(),y=(Pair)i.readUnshared();eq(true,x!=y);eq(true,x.node==y.node);}
        eq(true,read(write(new Canon()))==Canon.ONE);
        Holder holder=new Holder();Rec rec=new Rec(holder);holder.rec=rec;Rec restored=(Rec)read(write(rec));eq(2,Rec.calls);eq(null,restored.holder().rec);eq(true,restored!=rec);eq(true,restored.holder()!=holder);
        eq(true,read(write(Kind.ACTIVE))==Kind.ACTIVE);eq(0L,ObjectStreamClass.lookup(Kind.class).getSerialVersionUID());eq(0L,ObjectStreamClass.lookup(Rec.class).getSerialVersionUID());eq(67L,ObjectStreamClass.lookup(Node.class).getSerialVersionUID());
        Custom custom=(Custom)read(write(new Custom(67)));eq(67,custom.n);eq(19,custom.extra);eq(List.of("local","high","low"),Custom.trace);fails(InvalidObjectException.class,()->read(write(new Custom(0))));
        Ext ext=new Ext();ext.n=67;ext.p=99;Ext e=(Ext)read(write(ext));eq(2,Ext.calls);eq(67,e.n);eq(99,e.p);
        fails(InvalidClassException.class,()->read(write(new BadChild())));
        byte[] own=write(new Node(67));for(var status:ObjectInputFilter.Status.values()){
            int[] calls={0};try(var i=input(own)){i.setObjectInputFilter(info->{if(info.serialClass()==Node.class){calls[0]++;return status;}return ObjectInputFilter.Status.UNDECIDED;});
                if(status==ObjectInputFilter.Status.REJECTED)fails(InvalidClassException.class,()->i.readObject());else eq(67,((Node)i.readObject()).n);eq(true,calls[0]>0);}
        }
        System.out.println("PASS checks="+checks);
    }
}
```
