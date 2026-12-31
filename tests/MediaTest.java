package io.github.hoffo1987.riva;
import java.io.*;
import java.util.*;
import java.lang.reflect.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
class MediaTest {
 static int n;
 static void expect(boolean b){n++;if(!b)throw new AssertionError("case "+n);}
 static Object invoke(String name,Object... args) throws Exception {
   Method m=Arrays.stream(MediaStoreIO.class.getDeclaredMethods()).filter(x->x.getName().equals(name)).findFirst().get();
   m.setAccessible(true);return m.invoke(null, args);
 }
 static void rejects(String name,Object... args) throws Exception {
   try{invoke(name,args);throw new AssertionError("accepted "+name);}
   catch(InvocationTargetException e){expect(e.getCause() instanceof IOException);}
 }
 static byte[] header(String s){return Arrays.copyOf(s.getBytes(StandardCharsets.ISO_8859_1), 32);}
 static Object checked(String name,Object... args) throws IOException {
  try {return invoke(name,args);}
  catch(InvocationTargetException err){
   if(err.getCause() instanceof IOException) throw (IOException)err.getCause();
   throw new AssertionError(err);
  } catch(Exception err){throw new AssertionError(err);}
 }
 static void variants() throws Exception {
  final String first = "https://cdninstagram.com/media?quality=1080&sig=1";
  final String second = "https://fbcdn.net/media?quality=720&sig=2";
  final String third = "https://fbcdn.net/media?quality=480&sig=3";
  List<String> all = Arrays.asList(first,second,third);
  List<String> tried = new ArrayList<>();
  String best=MediaStoreIO.firstAvailable(all,"video","Instagram",null,url->{tried.add(url);return url;});
  expect(best.equals(first) && tried.equals(Collections.singletonList(first)));
  for(int http:new int[]{400,403,404,408,410,415,416,500,502,503,504}){
   tried.clear();
   List<String> withDuplicates=Arrays.asList(null,"content://bad",first,first+"#test",first,
           "https://cdninstagram.com.evil.example/file","https://tiktok.com/x",second,third);
   String url=MediaStoreIO.firstAvailable(withDuplicates,"video","Instagram",null,x->{
     tried.add(x);checked("checkStatus",x.equals(first)?http:200,null);return x;
   });
   expect(second.equals(url) && tried.equals(Arrays.asList(first,second)));
  }
  for(int http:new int[]{401,407,429,451,503}){
   tried.clear();
   try {
    MediaStoreIO.firstAvailable(all,"video","Instagram",null,x->{
     tried.add(x);checked("checkStatus",http,http==503?"120":null);return x;
    });throw new AssertionError("ignored http "+http);
   } catch(IOException stop){
    expect(tried.equals(Collections.singletonList(first)));
    expect(MediaStoreIO.stopBatch(stop) == (http != 451));
   }
  }
  tried.clear();
  try{
   MediaStoreIO.firstAvailable(all,"video","Instagram",null,x->{tried.add(x);throw new IOException("disk");});
   throw new AssertionError("storage failure ignored");
  }catch(IOException stop){expect(tried.equals(Collections.singletonList(first)));}
  tried.clear();
  try{
   MediaStoreIO.firstAvailable(all,"image","Instagram",(n,t)->false,x->{tried.add(x);return x;});
   throw new AssertionError("cancellation ignored");
  }catch(IOException stop){expect(tried.isEmpty());expect(MediaStoreIO.stopBatch(stop));}
  try{
   MediaStoreIO.firstAvailable(all,"image","Instagram",null,x->{
    tried.add(x);Thread.currentThread().interrupt();checked("checkStatus",404,null);return x;
   });throw new AssertionError("worker interruption ignored");
  }catch(IOException stop){expect(tried.equals(Collections.singletonList(first)) && MediaStoreIO.stopBatch(stop));}
  finally{Thread.interrupted();}
  tried.clear();
  try{
   MediaStoreIO.firstAvailable(all,"audio","Instagram",null,x->{tried.add(x);return x;});
   throw new AssertionError("unsupported format");
  }catch(IOException stop){expect(tried.isEmpty());}
  for(String kind:new String[]{"video","image"}){
   byte[] jpg=header("\377\330\377"),mp4=header("0000ftypisom");
   boolean video="video".equals(kind);
   tried.clear();
   String saved=MediaStoreIO.firstAvailable(all,kind,"Instagram",null,x->{
    tried.add(x);
    byte[] body=x.equals(first)?(video?jpg:mp4):x.equals(second)?header("<html>login"):(video?mp4:jpg);
    return checked("readFormat",new ByteArrayInputStream(body),new byte[32],kind).toString();
   });
   expect(saved.equals(video?"MP4":"JPEG") && tried.equals(all));
  }
  rejects("readFormat",new ByteArrayInputStream(new byte[5]),new byte[32],"image");
  tried.clear();
  String complete=MediaStoreIO.firstAvailable(all,"video","Instagram",null,x->{
   tried.add(x);
   if(x.equals(first))checked("responseSize",206,2L,"bytes 0-1/3");
   if(x.equals(second))checked("checkSize",1025L,1024L);
   return x;
  });
  expect(complete.equals(third) && tried.equals(all));
  tried.clear();
  List<String> many = new ArrayList<>();
  for(int i=0;i<32;i++)many.add("https://tiktokcdn.com/clip.mp4?quality="+i);
  try{
   MediaStoreIO.firstAvailable(many,"video","TikTok",null,x->{tried.add(x);checked("checkStatus",410,null);return x;});
   throw new AssertionError("no valid alternative");
  }catch(IOException stop){
   expect(tried.equals(many.subList(0,8)) && !stop.getMessage().contains("https://"));
   expect(!MediaStoreIO.stopBatch(stop));
  }
 }
 public static void main(String[] args) throws Exception {
  for(String h:new String[]{"cdninstagram.com","my.fbcdn.net","InStaGraM.COM:443","www.instagram.com"})expect(MediaStoreIO.allowed("https://"+h+"/p/photo?qp=633-2.7%2F#test","Instagram"));
  for(String h:new String[]{"tiktokcdn.com","p.tiktokv.us","cdn.tiktokcdn-eu.com","www.tiktok.com"})expect(MediaStoreIO.allowed("https://"+h,"TikTok"));
  for(String bad:new String[]{"content://instagram.com","https://fbcdn.net:40","https://user@instagram.com","https://cdninstagram.com@other.com","https://x.оinstagram.com","https://notinstagram.com","https://fbcdn.net.other.org","http://www.instagram.com","https://cdn.tiktokcdn.com","https://instagram.com\\@unrelated.local","https://fbcdn.net.","https://fbcdn.net%0A","https://instagram.com:","//fbcdn.net","javascript:window.close()",null})expect(!MediaStoreIO.allowed(bad,"Instagram"));
  expect(!MediaStoreIO.allowed("https://fbcdn.net","Import"));
  expect(!MediaStoreIO.allowed("https://tiktok.com",null));
  expect((long)invoke("responseSize",200,-1L,null) == -1L);
  expect((long)invoke("responseSize",206,100L,"bytes 0-99/100") == 100L);
  expect((long)invoke("responseSize",206,-1L,"bytes 0-4/5") == 5L);
  for(String bad:new String[]{"bytes 1-4/5","bytes 0-3/5","bytes 0-4/6","bytes 0-3/*","bytes 0-3/4",null})rejects("responseSize",206,5L,bad);
  expect((long)invoke("probeSize","bytes 3000-4095/4096",3000L,4095L,1096L)==4096L);
  for(String bad:new String[]{"bytes 0-4095/4096","bytes 3000-4096/4096","bytes 3000-2000/4096","bytes 3000-4096/4100","bytes 3000-4095/*",null})rejects("probeSize",bad,3000L,4095L,-1L);
  rejects("probeSize","bytes 3000-4095/4096",3000L,4095L,2000L);
  expect(MediaStoreIO.variantLimit("video","Instagram")==32);
  expect(MediaStoreIO.variantLimit("image","Instagram")==8);
  String[] headers={"\377\330\377","\211PNG\r\n\032\n","GIF87a","RIFF0000WEBP","\032E\337\243","0000ftypisom","0000ftypavif","0000ftypmif1","0000ftypqt  ","0000ftyp3gp4"};
  String[] formats={"JPEG","PNG","GIF","WEBP","WEBM","MP4","AVIF","HEIC","MOV","GPP"};
  for(int i=0;i<headers.length;i++)expect(formats[i].equals(invoke("detect",header(headers[i])).toString()));
  rejects("detect",header("<html>login"));
  byte[] media=new byte[128*1024+15];new Random(44).nextBytes(media);
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  expect((long)invoke("copy",new ByteArrayInputStream(media),out,0L,-1L,(long)media.length,null)==media.length);
  expect(Arrays.equals(media,out.toByteArray()));
  rejects("copy",new ByteArrayInputStream(media),out,0L,1024L,(long)media.length,null);
  rejects("copy",new ByteArrayInputStream(media),out,0L,media.length+1L,(long)media.length,null);
  rejects("copy",new ByteArrayInputStream(media),out,0L,-1L,1024L,null);
  rejects("copy",new ByteArrayInputStream(media),out,0L,-1L,(long)media.length,(MediaStoreIO.Progress)(x,y)->false);
  Path f=Paths.get("build/media-test.boxes");
  ByteBuffer b=ByteBuffer.allocate(24).putInt(12).putInt(0x6d6f6f76).putInt(88).putInt(12).putInt(0x6d646174).putInt(55);
  Files.write(f,b.array());
  try (FileChannel fc=FileChannel.open(f)){
   invoke("checkBoxes",fc,24L);n++;rejects("checkBoxes",fc,12L);rejects("checkBoxes",fc,23L);rejects("checkBoxes",fc,25L);
  }
  variants();
  System.out.println("OK "+n+" media checks");
 }
}

