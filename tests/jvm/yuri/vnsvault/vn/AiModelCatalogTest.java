package yuri.vnsvault.vn;

import java.util.*;

public final class AiModelCatalogTest {
 static int checks;
 static void check(boolean value){if(!value)throw new AssertionError("Check "+(checks+1));checks++;}
 public static void main(String[] args)throws Exception{
  check(AiModelCatalog.modelsUrl("https://api.example.com/v1/chat/completions/").toString().equals("https://api.example.com/v1/models"));
  check(AiModelCatalog.modelsUrl("https://generativelanguage.googleapis.com/v1beta/openai").toString().endsWith("/v1beta/openai/models"));
  check(AiModelCatalog.modelsUrl("http://127.0.0.1:11434/v1/models").toString().equals("http://127.0.0.1:11434/v1/models"));
  try{AiModelCatalog.modelsUrl("http://example.com/v1");throw new AssertionError("http accepted");}catch(java.io.IOException expected){checks++;}
  try{AiModelCatalog.modelsUrl("https://example.com/v1?key=unsafe");throw new AssertionError("query accepted");}catch(java.io.IOException expected){checks++;}
  check(AiModelCatalog.parse("{\"data\":[{\"id\":\"z\"},{\"id\":\"a\"},{\"id\":\"z\"},{\"id\":\"\"},null]}").equals(Arrays.asList("a","z")));
  try{AiModelCatalog.parse("{\"data\":[]}");throw new AssertionError("empty accepted");}catch(java.io.IOException expected){checks++;}
  ModelSettings.Profile p=new ModelSettings.Profile("https://api.example.com/v1","test",Arrays.asList("local-fixture-key"));
  check(AiModelCatalog.keysFor("https://api.example.com/v1","",p).equals(p.keys));
  check(AiModelCatalog.keysFor("https://new.example.com/v1","",p).isEmpty());
  check(AiModelCatalog.keysFor("https://api.example.com:8443/v1","",p).isEmpty());
  check(AiModelCatalog.keysFor("https://new.example.com/v1","new-key",p).equals(Arrays.asList("new-key")));
  check(ModelSettings.sameOrigin("https://api.example.com/v1","https://api.example.com:443/v2"));
  check(!ModelSettings.sameOrigin("https://api.example.com/v1","https://api.example.com:8443/v1"));
  System.out.println("AI model catalog: "+checks+" checks passed");
 }
}
