package com.hatkid.mkxpz;

import java.io.File;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

/** Check the actual Ruby bridge rather than claiming a preference means it is active. */
public final class RgssHealth {
 private RgssHealth(){}
 public static JSONObject read(File directory){
  if(directory==null)return new JSONObject();
  File file=new File(directory,"health.json");
  try{if(file.isFile()&&file.length()<=8192)return new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));}catch(Exception ignored){}
  return new JSONObject();
 }
 public static String error(JSONObject value){
  if(!"failed".equals(value.optString("state"))&&!"tick-error".equals(value.optString("stage")))return "";
  String kind=value.optString("errorClass","").replaceAll("[^A-Za-z0-9_:]","");
  if(kind.length()>60)kind=kind.substring(0,60);
  return "Lỗi trợ giúp RGSS"+(kind.isEmpty()?"":" ("+kind+")")+". Hãy xuất nhật ký trong menu Yuri.";
 }
 public static String waiting(JSONObject value){
  String problem=error(value);if(!problem.isEmpty())return problem;
  return "ready".equals(value.optString("state"))?"Đang chờ khung hình":"Đang khởi tạo trợ giúp RGSS";
 }
}
