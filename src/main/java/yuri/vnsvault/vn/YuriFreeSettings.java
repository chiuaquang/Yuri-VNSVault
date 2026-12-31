package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.*;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;

/** Translation provider configuration, independent of any game-chat capability. */
final class YuriFreeSettings {
 static final String PROVIDER="yuri-free";
 static final String MODEL="deepseek/deepseek-v4.1-flash-1214-jb";
 static void show(Activity a){
  YuriUi ui=new YuriUi(a);LinearLayout l=new LinearLayout(a);l.setOrientation(1);l.setPadding(ui.dp(18),ui.dp(8),ui.dp(18),ui.dp(8));
  ModelSettings.Profile p;
  try{p=ModelSettings.get(a,PROVIDER);}catch(Exception e){Toast.makeText(a,"Không đọc được cấu hình đã lưu.",Toast.LENGTH_LONG).show();return;}
  EditText ep=new EditText(a);ep.setHint("Endpoint https://…/v1");ep.setSingleLine();ep.setText(p.endpoint);l.addView(ep);
  TextView model=new TextView(a);model.setText("Model: "+MODEL);l.addView(model);
  EditText key=new EditText(a);key.setHint("API key riêng (tùy chọn) · mỗi key một dòng");key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setTransformationMethod(PasswordTransformationMethod.getInstance());l.addView(key);
  CheckBox clear=new CheckBox(a);clear.setText("Xóa key riêng đã lưu");l.addView(clear);
  TextView note=new TextView(a);note.setText("Yuri DeepSeek Free dùng relay mặc định, không cần API key. Máy chủ có giới hạn lượt sử dụng. Key riêng được mã hóa; không tự đổi model.");l.addView(note);
  AlertDialog d=new AlertDialog.Builder(a).setTitle("Cấu hình Yuri DeepSeek Free").setView(l).setNegativeButton("Hủy",null).setNeutralButton("Relay mặc định",null).setPositiveButton("Lưu",null).create();
  d.show();d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{ep.setText(ModelSettings.defaultEndpoint(PROVIDER));clear.setChecked(true);key.setText("");});
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{ModelSettings.save(a,PROVIDER,ep.getText().toString().trim(),MODEL,key.getText().toString(),clear.isChecked());d.dismiss();}catch(Exception e){Toast.makeText(a,"Không lưu được. Kiểm tra endpoint và API key.",Toast.LENGTH_LONG).show();}});
 }
 private YuriFreeSettings(){}
}
