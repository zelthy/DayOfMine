package com.dayofmine.homepage;

import com.dayofmine.user.User;
import jakarta.persistence.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.*;

@Service
public class HomepageService {
 public static final int MAX_ASSET_BYTES=10*1024*1024;
 public static final long MAX_ACCOUNT_BYTES=100L*1024*1024;
 private final HomepageStateRepository states;
 private final HomepageAssetRepository assets;
 private final ObjectMapper json;
 private final EntityManager em;
 public HomepageService(HomepageStateRepository s,HomepageAssetRepository a,ObjectMapper j,EntityManager e){states=s;assets=a;json=j;em=e;}
 public record View(long revision,JsonNode data){}
 public record Input(long revision,String mutationId,JsonNode data){}
 public static class Conflict extends RuntimeException { public Conflict(String message){super(message);} }
 private void lock(Long user){if(em.find(User.class,user,LockModeType.PESSIMISTIC_WRITE)==null)throw new NoSuchElementException("账号不存在");}
 private JsonNode empty(){return json.readTree("{\"posts\":[],\"links\":[],\"categories\":[\"开发笔记\",\"工程实践\",\"学习随记\"],\"projects\":[{\"id\":\"dayofmine\",\"name\":\"DayOfMine\",\"url\":\"/\"}]}");}
 private View view(HomepageState s){return new View(s.revision,json.readTree(s.document));}
 @Transactional(readOnly=true) public View get(Long user){return states.findById(user).map(this::view).orElseGet(()->new View(0,empty()));}
 @Transactional public View save(Long user,Input in){
  if(in==null||in.revision()<0)throw new IllegalArgumentException("版本无效");
  uuid(in.mutationId());
  String document=json.writeValueAsString(in.data());
  if(document.getBytes(StandardCharsets.UTF_8).length>2*1024*1024)throw new IllegalArgumentException("文章总大小超过 2 MB，请导出归档后重试");
  lock(user);
  HomepageState state=states.findById(user).orElseGet(()->{var s=new HomepageState();s.userId=user;return s;});
  String hash=hash(document.getBytes(StandardCharsets.UTF_8));
  if(in.mutationId().equals(state.mutationId)){
   if(!hash.equals(state.mutationHash))throw new Conflict("同一次保存的数据不一致，请重新载入");
   return view(state);
  }
  if(state.revision!=in.revision())throw new Conflict("其他设备已更新内容。当前输入已保留，请先导出备份，再重新载入服务器内容");
  validate(user,in.data());
  state.document=document;state.revision++;state.mutationId=in.mutationId();state.mutationHash=hash;
  return view(states.save(state));
 }
 private static String text(JsonNode node,String field,int max){
  JsonNode v=node.path(field);
  if(!v.isTextual()||v.asText().length()>max)throw new IllegalArgumentException("字段无效："+field);
  return v.asText();
 }
 private static JsonNode array(JsonNode node,String field,int max){
  var v=node.path(field);if(!v.isArray()||v.size()>max)throw new IllegalArgumentException("列表无效："+field);return v;
 }
 private static void unique(Set<String> ids,String id){if(id.isBlank()||!ids.add(id))throw new IllegalArgumentException("记录标识重复或为空");}
 private void validate(Long user,JsonNode data){
  if(data==null||!data.isObject())throw new IllegalArgumentException("正文数据无效");
  Set<String> categories=new HashSet<>();
  for(var c:array(data,"categories",100)){
   if(!c.isTextual()||c.asText().isBlank()||c.asText().length()>24||Set.of("全部","草稿").contains(c.asText()))throw new IllegalArgumentException("分类无效");
   unique(categories,c.asText());
  }
  if(categories.isEmpty())throw new IllegalArgumentException("至少保留一个分类");
  Set<String> ids=new HashSet<>();
  for(var post:array(data,"posts",1000)){
   unique(ids,text(post,"id",100));
   if(text(post,"title",200).isBlank()||text(post,"body",500000).isBlank())throw new IllegalArgumentException("标题和正文不能为空");
   text(post,"summary",500);
   if(!categories.contains(text(post,"category",24)))throw new IllegalArgumentException("文章分类不存在");
   try{java.time.LocalDate.parse(text(post,"date",10));}catch(Exception e){throw new IllegalArgumentException("日期无效");}
   if(!post.path("draft").isBoolean())throw new IllegalArgumentException("草稿状态无效");
   for(var tag:array(post,"tags",20))if(!tag.isTextual()||tag.asText().length()>80)throw new IllegalArgumentException("标签无效");
   if(!post.has("attachments"))continue;
   Set<String> attachmentIds=new HashSet<>();Set<String> paths=new HashSet<>();
   for(var a:array(post,"attachments",200)){
    String id=text(a,"id",36);uuid(id);unique(attachmentIds,id);unique(paths,text(a,"path",1000));
    text(a,"name",255);text(a,"type",128);
    var asset=assets.findByIdAndUserId(id,user).orElseThrow(()->new IllegalArgumentException("附件尚未上传或不属于当前账号"));
    if(!a.path("size").isIntegralNumber()||a.path("size").asLong()!=asset.size)throw new IllegalArgumentException("附件大小不一致");
   }
  }
  ids.clear();
  for(var project:array(data,"projects",100)){
   unique(ids,text(project,"id",100));if(text(project,"name",80).isBlank())throw new IllegalArgumentException("链接名称不能为空");
   String rawUrl=text(project,"url",2048);try{var url=java.net.URI.create(rawUrl);boolean relative=rawUrl.startsWith("/")&&!rawUrl.startsWith("//")&&url.getScheme()==null&&url.getHost()==null;boolean absolute=Set.of("http","https").contains(url.getScheme())&&url.getHost()!=null;if(!relative&&!absolute)throw new IllegalArgumentException();}catch(Exception e){throw new IllegalArgumentException("链接网址无效");}
  }
  array(data,"links",100);
 }
 public static void uuid(String value){try{if(value==null||value.length()!=36||!UUID.fromString(value).toString().equalsIgnoreCase(value))throw new IllegalArgumentException();}catch(Exception e){throw new IllegalArgumentException("附件或保存标识无效");}}
 private static String hash(byte[] bytes){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}catch(Exception e){throw new IllegalStateException(e);}}
 @Transactional public void upload(Long user,String id,byte[] content){
  uuid(id);if(content.length>MAX_ASSET_BYTES)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"单个附件不能超过 10 MB");
  lock(user);String hash=hash(content);var existing=assets.findById(id);
  if(existing.isPresent()){
   var old=existing.get();if(!old.userId.equals(user))throw new NoSuchElementException("附件不存在");
   if(!old.sha256.equals(hash))throw new Conflict("附件标识对应的内容不同，请重新导入附件");
   return;
  }
  if(assets.usedBytes(user)+content.length>MAX_ACCOUNT_BYTES)throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"当前账号附件空间已达到 100 MB");
  var asset=new HomepageAsset();asset.id=id;asset.userId=user;asset.sha256=hash;asset.size=content.length;asset.content=content;assets.save(asset);
 }
 @Transactional(readOnly=true) public byte[] download(Long user,String id){uuid(id);return assets.findByIdAndUserId(id,user).orElseThrow(()->new NoSuchElementException("附件不存在")).content;}
}
