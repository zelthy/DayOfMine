package com.dayofmine.homepage;

import com.dayofmine.auth.CurrentUser;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestController @RequestMapping("/api/v1/homepage")
public class HomepageController {
 private final HomepageService service;
 public HomepageController(HomepageService service){this.service=service;}
 @GetMapping public ResponseEntity<HomepageService.View> get(Authentication auth){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.get(CurrentUser.id(auth)));}
 @PutMapping public HomepageService.View save(Authentication auth,@RequestBody HomepageService.Input input){return service.save(CurrentUser.id(auth),input);}
 @PutMapping(value="/assets/{id}",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
 @ResponseStatus(HttpStatus.NO_CONTENT)
 public void upload(Authentication auth,@PathVariable String id,@RequestParam("file") MultipartFile file)throws IOException{
  if(file.getSize()>HomepageService.MAX_ASSET_BYTES)throw new MaxUploadSizeExceededException(HomepageService.MAX_ASSET_BYTES);
  service.upload(CurrentUser.id(auth),id,file.getBytes());
 }
 @GetMapping("/assets/{id}") public ResponseEntity<byte[]> download(Authentication auth,@PathVariable String id){
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options","nosniff").header("Content-Security-Policy","sandbox").header("Content-Disposition","attachment").contentType(MediaType.APPLICATION_OCTET_STREAM).body(service.download(CurrentUser.id(auth),id));
 }
 @ExceptionHandler(HomepageService.Conflict.class) @ResponseStatus(HttpStatus.CONFLICT)
 public Map<String,String> conflict(HomepageService.Conflict e){return Map.of("code","HOMEPAGE_CONFLICT","message",e.getMessage());}
 @ExceptionHandler(MaxUploadSizeExceededException.class) @ResponseStatus(HttpStatus.PAYLOAD_TOO_LARGE)
 public Map<String,String> tooLarge(){return Map.of("code","UPLOAD_TOO_LARGE","message","单个附件不能超过 10 MB");}
}
