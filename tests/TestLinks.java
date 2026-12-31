package io.github.hoffo1987.riva;
public class TestLinks {
 static int count; static void check(boolean ok) { if(!ok) throw new AssertionError("case "+count); count++; }
 public static void main(String[] args) {
  String ig = "https://www.instagram.com/";
  String story = ig+"stories/marina/8765";
  String post = ig+"p/Pq567_84-c/";
  for (String invalid:new String[]{null,"","https://","instagram.com.evil.example/","http://instagram.com/","file:///tmp/x","https://www.instagram.com@other.net/","https://instagram.com:8080/","https://ig.com/","https://m.instagram.com.evil.net/","https://user@instagram.com","https://@instagram.com","https://instagram.com:/","https://instagram.com:0443/","https://instagram.com./","https://tiktok.com.evil.net","https://instagram.com:443@tiktok.com/","https://instagram.com\\@bad.com/","https://instagram.com\n","https://media.instagram.com","https://www.instagraм.com","https://instag%72am.com/","https://evil.com/?q=https://instagram.com/"}) {
   check(Links.origin(invalid)==null); check(!Links.canAuto(invalid));
  }
  check(Links.publicAddress(post+"?utm_source=test&igsh=abc#hello").equals(post));
  check(Links.publicAddress(post+"?igshid=a&img_index=2&utm_source=test").equals(post+"?img_index=2"));
  check(Links.publicAddress(ig+"share/reel/A1/?igsh=abc").equals(ig+"share/reel/A1/?igsh=abc"));
  check(Links.publicAddress(story+"?igsh=abc").equals(story+"?igsh=abc"));
  check(Links.offer(null)==null);
  check(Links.offer("   ")==null);
  check(Links.offer(ig+"test/")==null);
  check(Links.offer("https://instagram.com.evil.example/reel/A1/")==null);
  check(Links.offer("content://instagram.com/p/ABC/")==null);
  check(Links.offer("guarda qui ("+post+").").equals(post));
  check(Links.offer("Trovato https://vt.tiktok.com/xyzabc/ qui").equals("https://vt.tiktok.com/xyzabc/"));
  check(Links.offer("instagram.com/reel/HELLO/").equals(ig.replace("www.","")+"reel/HELLO/"));
  check(Links.offer("z".repeat(16500)+post)==null);
  String second="https://vt.tiktok.com/xyzabc/";
  check(Links.all(null).isEmpty() && Links.all(ig+"test/ e basta").isEmpty());
  check(Links.all("Prima "+post+" poi "+second+".").equals(java.util.Arrays.asList(post, second)));
  check(Links.all(second+"\n"+post).equals(java.util.Arrays.asList(second, post)));
  check(Links.all(post+"?igsh=a "+second+" "+post+"?igsh=b "+second).equals(java.util.Arrays.asList(post+"?igsh=a", second)));
  check(Links.all(post+","+second+";"+post).equals(java.util.Arrays.asList(post, second)));
  check(Links.all("["+post+"]("+post+")").equals(java.util.Arrays.asList(post)));
  check(Links.all("https://youtu.be/dQw4w9WgXcQ "+ig+"test/ "+post).equals(java.util.Arrays.asList(post)));
  check(Links.all("z ".repeat(8180)+post).isEmpty());
  StringBuilder list=new StringBuilder();
  for (int i=100; i<250; i++) list.append(ig).append("p/ABC").append(i).append("/ ");
  check(Links.all(list).size()==100 && Links.all(list).get(99).endsWith("ABC199/"));
  check(Links.extract(null)==null);
  check(Links.extract("prima https://example.com/ poi <"+post+">").equals(post));
  check(Links.extract("guarda qui ("+post+").").equals(post));
  check(Links.extract("  instagram.com/p/ABC/  ").equals("https://instagram.com/p/ABC/"));
  check(Links.extract("https://other.invalid/?url=https://www.instagram.com/")==null);
  check(Links.extract("https://")==null);
  check(Links.extract("https://)")==null);
  check("TikTok".equals(Links.origin("https://vm.tiktok.com/abcd/?t=3")));
  check("TikTok".equals(Links.origin("https://vt.tiktok.com/abcd/")));
  check("TikTok".equals(Links.origin("https://m.tiktok.com/abcd/")));
  check("TikTok".equals(Links.origin("https://lite.tiktok.com/abcd/")));
  check("Instagram".equals(Links.origin("HTTPS://M.Instagram.Com:443/p/XX")));
  check(Links.extract(ig+"test/ "+post).equals(post));
  check(Links.extract("["+post+"]("+post+")").equals(post));
  check(Links.matches(post,ig+"reel/Pq567_84-c/embed/captioned/"));
  check(!Links.matches(post,ig+"reel/Other/embed/"));
  check(Links.canAuto(post));
  check(Links.canAuto(story));
  check(Links.canAuto(ig+"marina/reel/XYZ-123"));
  check(Links.canAuto(ig+"share/p/XYZ-123"));
  check(Links.canAuto(ig+"share/reel/XYZ-123"));
  check(Links.canAuto(ig+"share/XYZ-123"));
  check(!Links.canAuto(ig+"explore/reel/XYZ-123"));
  check(!Links.canAuto(ig+"accounts/login"));
  check(!Links.canAuto("https://m.tiktok.com/p/XYZ-123"));
  check(!Links.canAuto(ig+"stories/highlights/987"));
  check(!Links.canAuto(ig+"stories/Fake../987"));
  check(!Links.canAuto(ig+"stories/my.name/0"));
  check(!Links.canAuto(ig+"stories/my.name/001"));
  check(!Links.canAuto(ig+"stories/.myname/11"));
  check(!Links.canAuto(ig+"p/post/123/"));
  check(!Links.canAuto(ig+"p/item/../211"));
  check(!Links.canAuto(ig+"share/p/"));
  check(!Links.canAuto(ig+"share/login"));
  check(!Links.canAuto(ig+"p/%2Ftest"));
  check(Links.matches(post+"?x=3#f",ig+"me/reels/Pq567_84-c/"));
  check(!Links.matches(post,ig+"me/reels/pq567_84-c/"));
  check(!Links.matches(post,post+"A"));
  check(Links.matches(story,ig+"stories/Marina/8765/"));
  check(!Links.matches(story,ig+"stories/marine/8765/"));
  check(!Links.matches(story,ig+"stories/marina/8766/"));
  check(Links.matches(ig+"share/XYZ/",post));
  check(Links.matches(ig+"share/story/XYZ/",story));
  check(!Links.matches(ig+"share/story/XYZ/",post));
  check(!Links.matches(ig+"share/p/XYZ/",story));
  check(!Links.matches(ig+"share/XYZ/",ig+"share/XYZ/"));
  String tt="https://www.tiktok.com/", id="6972173275744996614";
  String video=tt+"@lexi.blue/video/"+id,photo=tt+"@lexi.blue/photo/"+id;
  check(Links.extract("Guarda su TikTok!\n"+video+"?lang=it.").equals(video+"?lang=it"));
  for (String share:new String[]{"https://vt.tiktok.com/ZSs57SrWd/",
          "https://vm.tiktok.com/ZMxyz/?a=1",tt+"t/ZMjhs12a/"}) {
   check(Links.canAuto(share));
   check(Links.mediaKey(share)==null);
   check(Links.matches(share,video));
   check(Links.matches(share,photo));
   check(!Links.matches(share,post));
   check(!Links.matches(share,tt));
  }
  for (String suffix:new String[]{"@lexi.blue/video/"+id+"?t=3#item","@user/photo/"+id,
          "v/"+id+".html","share/video/"+id,"player/v1/"+id,"embed/v2/"+id})
   check(Links.matches(video,tt+suffix));
  check(!Links.matches(video,video+"2"));
  check(!Links.matches(ig+"share/foo/",video));
  for (String suffix:new String[]{"@user/video/123","@user/photo/","@user/video/"+id+"/extra",
          "@name","t/a","foryou","login?redirect="+video,"@abc/video/000000000000","@foo/video/"+id+"%2f"})
   check(!Links.canAuto(tt+suffix));
  String highlights=ig+"stories/highlights/17891413903502821/";
  check(Links.mediaKey(highlights).equals("highlight:17891413903502821"));
  check(Links.isStory(highlights));
  check(Links.isStory(story));
  check(Links.isStory(ig+"stories/nasa/"));
  check(!Links.isStory(ig+"p/ABC/"));
  check(Links.matches(ig+"share/highlight/AbC_",highlights));
  check(!Links.matches(highlights,ig+"stories/highlights/17891413903502822/"));
  check(!Links.matches(highlights,story));
  check(Links.matches(tt+"@/photo/"+id,photo));
  check(Links.isStory(tt+"@user/story/"+id));
  check(Links.isStory(video+"?story_type=1&x=3"));
  check(Links.isStory(video+"?x=3&aweme_type=40"));
  check(!Links.isStory(video+"?story_type=11"));
  check(!Links.isStory(video+"?source=story_type=1"));
  check(!Links.canAuto(tt+"@user/story/"));
  check(!Links.canAuto(ig+"stories/highlights/"));
  check(!Links.canAuto(ig+"stories/../"));
  // Spellings that people really share. Each one has to reach the same post, never another host.
  String plain="https://instagram.com/p/Pq567_84-c/";
  check(post.equals(Links.extract("http://www.instagram.com/p/Pq567_84-c/")));
  check("https://vm.tiktok.com/ZMabcd12/".equals(Links.extract("Guarda! http://vm.tiktok.com/ZMabcd12/.")));
  check(post.equals(Links.extract("https://instagr.am/p/Pq567_84-c/")));
  check(post.equals(Links.extract("http://www.instagr.am/p/Pq567_84-c/")));
  check(Links.extract("https://instagr.am.evil.net/p/Pq567_84-c/")==null);
  check(Links.origin("https://instagr.am/p/Pq567_84-c/")==null);
  String wrapped="https://l.instagram.com/?u=https%3A%2F%2Fwww.instagram.com%2Fp%2FPq567_84-c%2F&e=AT0abc";
  check(post.equals(Links.extract(wrapped)));
  check(video.equals(Links.extract("https://l.instagram.com/?e=x&u="+java.net.URLEncoder.encode(video))));
  check(Links.extract("https://l.instagram.com/?u="+java.net.URLEncoder.encode(wrapped))==null);
  for (String target:new String[]{"https://www.instagram.com@evil.net/p/ABC/","https://instagram.com.evil.net/p/ABC/",
          "https://www.instagram.com:8443/p/ABC/","javascript:alert(1)","file:///p/ABC","%"})
   check(Links.extract("https://l.instagram.com/?u="+java.net.URLEncoder.encode(target))==null);
  check(Links.extract("https://l.instagram.com.evil.net/?u="+java.net.URLEncoder.encode(post))==null);
  check(Links.origin(wrapped)==null);
  check(plain.equals(Links.extract("Guarda instagram.com/p/Pq567_84-c/ che bello")));
  check(plain.equals(Links.extract("Reel:instagram.com/p/Pq567_84-c/")));
  check("https://vm.tiktok.com/ZMabcd12/".equals(Links.extract("aperto da vm.tiktok.com/ZMabcd12/, ieri")));
  for (String other:new String[]{"evil.net/instagram.com/p/ABC/","my-instagram.com/p/ABC/","me@instagram.com/p/ABC/",
          "evil.net/?q=instagram.com/p/ABC/","https://evil.net/?q=|instagram.com/p/ABC/","xinstagram.com/p/ABC/"})
   check(Links.extract(other)==null);
  check("https://instagram.com".equals(Links.extract("instagram.com")));
  check(Links.extract("ne parla instagram.com ogni giorno")==null);
  check((post+"?a=1%7C2&b=100%25").equals(Links.extract(post+"?a=1|2&b=100%")));
  check(("tt:"+id).equals(Links.mediaKey(Links.extract(video+"?q=a|b"))));
  for (String after:new String[]{"\uD83D\uDE0D","\u2069","\u200f","。","”","*"})
   check(post.equals(Links.extract("\u2068"+post+after)));
  check(post.equals(Links.extract("("+post+")\uD83D\uDE0D")));
  for (String suffix:new String[]{"c/17900000000000000/","c/17900000000000000/r/17911111111111111","comments/","comments"}) {
   check(post.equals(Links.extract(post+suffix)));
   check((post+"?img_index=2").equals(Links.extract(post+suffix+"?img_index=2")));
   check(Links.matches(post,post+suffix));
   check(post.equals(Links.publicAddress(post+suffix+"?igsh=abc")));
  }
  check((ig+"nasa/reel/ABC/").equals(Links.extract(ig+"nasa/reel/ABC/comments/")));
  check(!Links.canAuto(post+"c/"));
  check(!Links.canAuto(post+"c/12/x/3"));
  check(!Links.matches(post,ig+"p/Other/c/17900000000000000/"));
  String encoded=ig+"s/aGlnaGxpZ2h0OjE3ODkxNDEzOTAzNTAyODIx?story_media_id=35_1&igsh=abc";
  // A highlight is shared from one of its stories: that one is what the person asked for.
  String one=highlights+"?story_media_id=35_1", oneKey="highlight:17891413903502821:35";
  check(one.equals(Links.extract(encoded)));
  check(oneKey.equals(Links.mediaKey(encoded))&&oneKey.equals(Links.mediaKey(one)));
  check(oneKey.equals(Links.mediaKey(highlights+"?igsh=abc&story_media_id=35_1")));
  check(oneKey.equals(Links.mediaKey(highlights+"?story_media_id=35")));
  check(Links.matches(encoded,one)&&Links.matches(one,encoded));
  check(!Links.matches(encoded,highlights)&&!Links.matches(highlights,one));
  check(!Links.matches(encoded,highlights+"?story_media_id=36_1"));
  check(Links.isStory(encoded)&&Links.igSeries(oneKey)&&Links.canAuto(one));
  check(one.equals(Links.publicAddress(encoded)));
  check(Links.matches(ig+"share/highlight/AbC_",one));
  // Anything else in that field is not a story, and the link keeps meaning the whole highlight.
  for (String odd:new String[]{"","0","01","-5","35_x","35_1_2","abc","123456789012345678901234","35%5f1","35/../36"}) {
   check("highlight:17891413903502821".equals(Links.mediaKey(highlights+"?story_media_id="+odd)));
   check(highlights.equals(Links.extract(ig+"s/aGlnaGxpZ2h0OjE3ODkxNDEzOTAzNTAyODIx?story_media_id="+odd)));
  }
  check("highlight:17891413903502821".equals(Links.mediaKey(highlights+"?other_story_media_id=35")));
  // While stories play, the address gains the number of the one on screen. Shared links stay strict.
  String all=ig+"stories/marina/";
  check(Links.within(all,story)&&!Links.matches(all,story));
  check(Links.within(all,all)&&Links.within(highlights,one)&&Links.within(one,one)&&Links.within(story,story+"/?r=1"));
  check(!Links.within(story,all)&&!Links.within(one,highlights));
  check(!Links.within(all,ig+"stories/marina2/8765/")&&!Links.within(all,ig+"stories/marin/8765/"));
  check(!Links.within(story,ig+"stories/marina/8766/")&&!Links.within(one,highlights+"?story_media_id=36_1"));
  check(!Links.within(all,one)&&!Links.within(highlights,story)&&!Links.within(all,post));
  check(!Links.within(highlights,ig+"stories/highlights/17891413903502822/?story_media_id=35_1"));
  check(!Links.within(ig+"share/story/AbC_",story)&&!Links.within(null,story)&&!Links.within(all,null));
  check(!Links.within(all,"https://www.instagram.com.evil.test/stories/marina/8765/"));
  check(highlights.equals(Links.extract("instagram.com/s/aGlnaGxpZ2h0OjE3ODkxNDEzOTAzNTAyODIx/")));
  check(!Links.canAuto(ig+"s/aGlnaGxpZ2h0OjA="));
  check(!Links.canAuto(ig+"s/c3Rvcnk6MTc4OTE0MTM5MDM1MDI4MjE="));
  check(!Links.canAuto(ig+"s/not-base64"));
  check(Links.matches(video,tt+"embed/"+id));
  check(Links.matches(video,tt+"embed/v3/"+id));
  check(Links.matches(video,tt+"%40lexi.blue/video/"+id));
  check(video.equals(Links.extract(tt+"%40lexi.blue/video/"+id)));
  check(!Links.canAuto(tt+"embed/@lexi.blue"));
  // Riva never offers YouTube, whatever the registry of extra sites says.
  for (String host:new String[]{"www.youtube.com/watch?v=dQw4w9WgXcQ","youtu.be/dQw4w9WgXcQ","m.youtube.com/shorts/dQw4w9WgXcQ",
          "music.youtube.com/watch?v=dQw4w9WgXcQ","www.youtube-nocookie.com/embed/dQw4w9WgXcQ","www.youtube.co.uk/watch?v=dQw4w9WgXcQ","youtube.googleapis.com/v/dQw4w9WgXcQ"}) {
   check(Links.origin("https://"+host)==null);
   check(Links.extract(host)==null);
   check(!Links.canAuto("https://"+host));
  }
  System.out.println("OK "+count+" link checks");
 }
}
