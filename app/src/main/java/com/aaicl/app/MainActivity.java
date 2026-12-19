package com.aaicl.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(16,21,30), PANEL = Color.rgb(27,35,48), TEXT = Color.rgb(236,242,252), MUTED = Color.rgb(147,161,183), ACCENT = Color.rgb(126,172,255);
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private LinearLayout screen, messages;
    private ScrollView scroll;
    private EditText input;
    private String cloneId;
    private JSONObject clone;
    private JSONArray config;
    private boolean busy;
    private boolean obedientMode;
    private Uri selectedImage;
    private LinearLayout toolResult;
    private TextView imageLabel, modelStatus;
    private final String[] serviceStates={"بررسی‌نشده","بررسی‌نشده","بررسی‌نشده"};
    private void updateService(int index,String state) {
        main.post(()->{ if(index>=0 && index<serviceStates.length){serviceStates[index]=state;refreshServiceStatus();} });
    }
    private void refreshServiceStatus() {
        if(modelStatus!=null) modelStatus.setText("۱: "+serviceStates[0]+"  |  ۲: "+serviceStates[1]+"  |  ۳: "+serviceStates[2]);
    }
    private void addServiceStatus() {
        modelStatus=text("",11,MUTED); refreshServiceStatus(); screen.addView(modelStatus);
    }

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        try (InputStream in = getAssets().open("config.json")) { config = new JSONArray(read(in, 256 * 1024)); }
        catch (Exception e) { config = new JSONArray(); }
        showHome();
    }
    @Override protected void onDestroy() { io.shutdownNow(); super.onDestroy(); }
    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private GradientDrawable shape(int color, int radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private TextView text(String s, int size, int color) { TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setGravity(Gravity.RIGHT); return t; }
    private Button button(String s) { Button b = new Button(this); b.setText(s); b.setTextColor(TEXT); b.setTextSize(13); b.setAllCaps(false); b.setBackground(shape(PANEL, 14)); return b; }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private void root() { modelStatus=null; screen = column(); screen.setPadding(dp(18),dp(14),dp(18),dp(12)); screen.setBackgroundColor(BG); setContentView(screen); }
    private void header(String title, String subtitle) {
        TextView a=text(title,26,TEXT); a.setTypeface(null,Typeface.BOLD); screen.addView(a);
        TextView b=text(subtitle,12,MUTED); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.setMargins(0,dp(4),0,dp(16)); screen.addView(b,p);
    }
    private File dir() { File f = new File(getFilesDir(),"clones"); if (!f.isDirectory() && !f.mkdirs()) throw new IllegalStateException("storage unavailable"); return f; }
    private File cloneFile(String id) { if (id == null || !id.matches("[0-9a-f-]{36}")) throw new IllegalArgumentException("invalid workspace"); return new File(dir(),id+".json"); }
    private synchronized void save() throws Exception { AtomicFile file = new AtomicFile(cloneFile(cloneId)); FileOutputStream out = file.startWrite(); try { out.write(clone.toString().getBytes(StandardCharsets.UTF_8)); file.finishWrite(out); } catch (Exception e) { file.failWrite(out); throw e; } }
    private synchronized JSONObject load(String id) throws Exception { AtomicFile f=new AtomicFile(cloneFile(id)); try (InputStream in=f.openRead()) { return new JSONObject(read(in,4*1024*1024)); } }
    private static String read(InputStream in,int max) throws Exception { ByteArrayOutputStream b=new ByteArrayOutputStream(); byte[] buf=new byte[8192]; int n,total=0; while((n=in.read(buf))!=-1) { total+=n; if(total>max) throw new Exception("response too large"); b.write(buf,0,n); } return b.toString("UTF-8"); }
    private void toast(String s) { new AlertDialog.Builder(this).setMessage(s).setPositiveButton("باشه",null).show(); }
    private void showHome() {
        cloneId=null; clone=null; root(); header("AAICL", "فضای هوشمند شما");
        Button add=button("＋    ساخت فضای جدید"); add.setTextColor(ACCENT); screen.addView(add,new LinearLayout.LayoutParams(-1,dp(54))); add.setOnClickListener(v->newClone());
        TextView label=text("فضاهای من",17,TEXT); label.setTypeface(null,Typeface.BOLD); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.setMargins(0,dp(24),0,dp(12)); screen.addView(label,lp);
        ScrollView listScroll=new ScrollView(this); LinearLayout list=column(); listScroll.addView(list); screen.addView(listScroll,new LinearLayout.LayoutParams(-1,0,1));
        File[] files; try { files=dir().listFiles((d,n)->n.endsWith(".json")); } catch(Exception e) { toast("دسترسی به حافظه ممکن نیست."); return; }
        if(files==null || files.length==0) { TextView empty=text("هنوز فضایی نساخته‌اید.",14,MUTED); empty.setPadding(0,dp(18),0,0); list.addView(empty); return; }
        java.util.Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
        for(File file:files) try {
            String id=file.getName().substring(0,36); JSONObject item=load(id); Button open=button("←     "+item.optString("name","فضای بدون نام")); open.setGravity(Gravity.RIGHT|Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(60)); p.setMargins(0,0,0,dp(9)); list.addView(open,p); open.setOnClickListener(v->{ try { cloneId=id; clone=load(id); showChat(); } catch(Exception e){ toast("باز کردن فضا ممکن نیست."); } });
        } catch(Exception ignored) { }
    }
    private void newClone() {
        EditText name=new EditText(this); name.setSingleLine(); name.setHint("نام فضا");
        new AlertDialog.Builder(this).setTitle("فضای جدید").setView(name).setNegativeButton("انصراف",null).setPositiveButton("ساخت",(d,w)->{
            String n=name.getText().toString().trim(); if(n.isEmpty()) { toast("نام فضا را وارد کنید."); return; }
            try { cloneId=UUID.randomUUID().toString(); clone=new JSONObject().put("name",n).put("memory","").put("messages",new JSONArray()); save(); showChat(); } catch(Exception e) { toast("ذخیره فضا ممکن نیست."); }
        }).show();
    }
    private void showChat() {
        root(); LinearLayout top=row(); Button back=button("‹"); top.addView(back,new LinearLayout.LayoutParams(dp(50),dp(44))); back.setOnClickListener(v->showHome());
        TextView title=text(clone.optString("name"),19,TEXT); title.setTypeface(null,Typeface.BOLD); top.addView(title,new LinearLayout.LayoutParams(0,-2,1)); screen.addView(top);
        LinearLayout actions=row(); Button memory=button("یادداشت"); actions.addView(memory,new LinearLayout.LayoutParams(0,dp(44),1)); memory.setOnClickListener(v->editMemory()); Button files=button("فایل‌ها"); actions.addView(files,new LinearLayout.LayoutParams(0,dp(44),1)); files.setOnClickListener(v->showFiles("")); Button tools=button("ابزارهای مدل"); tools.setTextColor(ACCENT); actions.addView(tools,new LinearLayout.LayoutParams(0,dp(44),1)); tools.setOnClickListener(v->showTools()); screen.addView(actions); addServiceStatus();
        android.widget.CheckBox mode=new android.widget.CheckBox(this); mode.setText("حالت پیشرفته"); mode.setTextColor(MUTED); mode.setChecked(obedientMode); mode.setOnCheckedChangeListener((v,checked)->obedientMode=checked); screen.addView(mode);
        TextView status=text("گفتگو",12,MUTED); LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2); sp.setMargins(0,dp(10),0,dp(10)); screen.addView(status,sp);
        scroll=new ScrollView(this); messages=column(); scroll.addView(messages); screen.addView(scroll,new LinearLayout.LayoutParams(-1,0,1)); renderMessages();
        LinearLayout compose=row(); input=new EditText(this); input.setTextColor(TEXT); input.setHintTextColor(MUTED); input.setHint("پیام خود را بنویسید..."); input.setTextSize(15); input.setMinLines(1); input.setMaxLines(4); input.setPadding(dp(14),dp(8),dp(14),dp(8)); input.setBackground(shape(PANEL,18)); compose.addView(input,new LinearLayout.LayoutParams(0,-2,1)); Button send=button("ارسال"); send.setTextColor(ACCENT); LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(dp(74),dp(50)); bp.setMargins(dp(8),0,0,0); compose.addView(send,bp); screen.addView(compose); send.setOnClickListener(v->send());
    }
    private void renderMessages() {
        messages.removeAllViews(); JSONArray h=clone.optJSONArray("messages"); if(h==null) return;
        for(int i=0;i<h.length();i++) { JSONObject m=h.optJSONObject(i); if(m==null) continue; boolean user="user".equals(m.optString("role")); TextView t=text(m.optString("content"),15,TEXT); t.setTextIsSelectable(true); t.setPadding(dp(15),dp(12),dp(15),dp(12)); t.setBackground(shape(user?Color.rgb(40,62,92):PANEL,16)); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.setMargins(user?dp(24):0,0,user?0:dp(24),dp(10)); messages.addView(t,p); }
        scroll.post(()->scroll.fullScroll(View.FOCUS_DOWN));
    }
    private void editMemory() {
        EditText edit=new EditText(this); edit.setGravity(Gravity.TOP|Gravity.RIGHT); edit.setText(clone.optString("memory","")); edit.setMinLines(6); edit.setMaxLines(14);
        new AlertDialog.Builder(this).setTitle("فضای کار").setView(edit).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{
            try { clone.put("memory",edit.getText().toString()); save(); } catch(Exception e) { toast("ذخیره ممکن نیست."); }
        }).show();
    }
    private void showFiles(String path) {
        if(cloneId==null) return;
        root(); LinearLayout top=row(); Button back=button("‹"); top.addView(back,new LinearLayout.LayoutParams(dp(50),dp(44))); back.setOnClickListener(v->{if(path.isEmpty()) showChat(); else {int end=path.lastIndexOf('/');showFiles(end<0?"":path.substring(0,end));}});
        TextView title=text(path.isEmpty()?"فایل‌های فضای کار":path,18,TEXT); title.setTypeface(null,Typeface.BOLD); top.addView(title,new LinearLayout.LayoutParams(0,-2,1)); screen.addView(top);
        Button add=button("＋    فایل جدید"); LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,dp(50)); ap.setMargins(0,dp(16),0,dp(12)); screen.addView(add,ap);
        add.setOnClickListener(v->{EditText fileName=new EditText(this);fileName.setSingleLine();fileName.setHint("نام فایل");new AlertDialog.Builder(this).setTitle("فایل جدید").setView(fileName).setNegativeButton("انصراف",null).setPositiveButton("ادامه",(d,w)->{String name=fileName.getText().toString().trim();if(name.isEmpty() || name.contains("/") || name.contains("\\")) {toast("نام فایل معتبر نیست.");return;}try{WorkspaceFiles wf=new WorkspaceFiles(getFilesDir(),cloneId);if(wf.list(path).contains(name)){toast("این فایل وجود دارد.");return;}editFile(path.isEmpty()?name:path+"/"+name,"",path);}catch(Exception e){toast("دسترسی به فایل ممکن نیست.");}}).show();});
        ScrollView view=new ScrollView(this); LinearLayout list=column(); view.addView(list); screen.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        try {
            WorkspaceFiles wf=new WorkspaceFiles(getFilesDir(),cloneId);
            for(String name:wf.list(path)) {
                Button item=button((name.endsWith("/")?"▸   ":"□   ")+name); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(54));p.setMargins(0,0,0,dp(8));list.addView(item,p);
                item.setOnClickListener(v->{String child=path.isEmpty()?name:path+"/"+name;if(name.endsWith("/")){showFiles(child.substring(0,child.length()-1));return;}try{byte[] data=wf.read(child);String contents=StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(data)).toString();editFile(child,contents,path);}catch(Exception e){toast("این فایل به صورت متن قابل نمایش نیست.");}});
            }
        } catch(Exception e) {toast("خواندن فایل‌ها ممکن نیست.");}
    }
    private void editFile(String path,String contents,String parent) {
        EditText edit=new EditText(this);edit.setGravity(Gravity.TOP|Gravity.RIGHT);edit.setText(contents);edit.setMinLines(6);edit.setMaxLines(14);
        new AlertDialog.Builder(this).setTitle(path).setView(edit).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",(d,w)->{try{new WorkspaceFiles(getFilesDir(),cloneId).write(path,edit.getText().toString().getBytes(StandardCharsets.UTF_8));showFiles(parent);}catch(Exception e){toast("ذخیره فایل ممکن نیست.");}}).show();
    }
    private void showTools() {
        if (cloneId == null || busy) return;
        root(); LinearLayout top=row(); Button back=button("‹"); top.addView(back,new LinearLayout.LayoutParams(dp(50),dp(44))); back.setOnClickListener(v->showChat());
        TextView title=text("ابزارها",20,TEXT); top.addView(title,new LinearLayout.LayoutParams(0,-2,1)); screen.addView(top); addServiceStatus();
        String[] titles={"ترجمه", "ثبت متن در جست‌وجو", "جست‌وجوی متن ثبت‌شده", "جست‌وجوی وب", "محاسبه", "اجرای کد", "ساخت تصویر", "تحلیل تصویر", "وضعیت اتصال"};
        String[] endpoints={"translate","ingest","debug-rag","debug-search","debug-code","debug-exec","generate-image","analyze-image","connection-status"};
        Spinner choice=new Spinner(this); ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,titles); choice.setAdapter(adapter); screen.addView(choice);
        EditText primary=new EditText(this); primary.setTextColor(TEXT); primary.setHintTextColor(MUTED); primary.setMinLines(2); screen.addView(primary);
        EditText secondary=new EditText(this); secondary.setTextColor(TEXT); secondary.setHintTextColor(MUTED); screen.addView(secondary);
        Button pick=button("انتخاب تصویر"); screen.addView(pick); imageLabel=text("تصویری انتخاب نشده",12,MUTED); screen.addView(imageLabel);
        pick.setOnClickListener(v->{Intent intent=new Intent(Intent.ACTION_GET_CONTENT); intent.setType("image/*"); intent.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(intent,42);});
        choice.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(android.widget.AdapterView<?> p) {}
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id) {
                String[] hints={"متن", "متن", "عبارت جست‌وجو", "عبارت جست‌وجو", "عبارت محاسباتی", "کد", "توصیف تصویر", "پرسش درباره تصویر", ""};
                primary.setHint(hints[pos]); primary.setVisibility(pos==8?View.GONE:View.VISIBLE);
                secondary.setVisibility(pos==0||pos==1||pos==5?View.VISIBLE:View.GONE);
                secondary.setHint(pos==0?"زبان مقصد، مثل fa":pos==1?"منبع (اختیاری)":"زبان، مثل python");
                boolean image=pos==7; pick.setVisibility(image?View.VISIBLE:View.GONE); imageLabel.setVisibility(image?View.VISIBLE:View.GONE);
            }
        });
        Button run=button("اجرا"); run.setTextColor(ACCENT); screen.addView(run,new LinearLayout.LayoutParams(-1,dp(48)));
        ScrollView sc=new ScrollView(this); toolResult=column(); sc.addView(toolResult); screen.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        run.setOnClickListener(v->{
            if(busy) return; final int pos=choice.getSelectedItemPosition(); final String a=primary.getText().toString().trim(), b=secondary.getText().toString().trim(); final Uri image=selectedImage; final String owner=cloneId;
            if(pos!=8 && a.isEmpty()){toast("متن درخواست را وارد کنید.");return;} if(pos==7 && image==null){toast("تصویر را انتخاب کنید.");return;}
            busy=true;run.setEnabled(false);toolResult.removeAllViews();toolResult.addView(text("در حال انجام...",14,MUTED));
            io.execute(()->{try {
                JSONObject body=new JSONObject();
                switch(pos){
                    case 0: body.put("text",a).put("target_lang",b.isEmpty()?"fa":b);break;
                    case 1: body.put("text",a).put("source",b.isEmpty()?"doc":b);break;
                    case 2: case 3: body.put("query",a);break;
                    case 4: body.put("code",a);break;
                    case 5: body.put("code",a).put("language",b.isEmpty()?"python":b);break;
                    case 6: body.put("prompt",a);break;
                    case 7: {
                        String mime=getContentResolver().getType(image);
                        if(!"image/jpeg".equals(mime)&&!"image/png".equals(mime)&&!"image/webp".equals(mime))throw new Exception("فرمت تصویر پشتیبانی نمی‌شود.");
                        try(InputStream in=getContentResolver().openInputStream(image);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                            if(in==null)throw new Exception("تصویر قابل خواندن نیست.");byte[] buffer=new byte[8192];int n,total=0;while((n=in.read(buffer))!=-1){total+=n;if(total>3*1024*1024)throw new Exception("تصویر بیش از ۳ مگابایت است.");out.write(buffer,0,n);}
                            body.put("question",a).put("image","data:"+mime+";base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP));
                        }break;
                    }
                }
                JSONObject result=transport(body,endpoints[pos],pos==8); String output=result.toString(2); Bitmap bitmap=null;
                if(pos==6 && result.optString("image").startsWith("data:image/")) {String data=result.getString("image");int comma=data.indexOf(',');byte[] bytes=android.util.Base64.decode(data.substring(comma+1),android.util.Base64.DEFAULT);bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bitmap==null)throw new Exception("تصویر دریافتی معتبر نیست.");new WorkspaceFiles(getFilesDir(),owner).write("images/"+UUID.randomUUID()+".jpg",bytes);output="تصویر ساخته شد و در فایل‌های این فضا ذخیره شد.";}
                final Bitmap rendered=bitmap;final String shown=output;
                main.post(()->{busy=false;if(!owner.equals(cloneId)||isFinishing())return;run.setEnabled(true);toolResult.removeAllViews();TextView t=text(shown,14,TEXT);t.setTextIsSelectable(true);toolResult.addView(t);if(rendered!=null){ImageView view=new ImageView(this);view.setAdjustViewBounds(true);view.setImageBitmap(rendered);toolResult.addView(view);}});
            } catch(Exception e){main.post(()->{busy=false;if(!owner.equals(cloneId)||isFinishing())return;run.setEnabled(true);toolResult.removeAllViews();toolResult.addView(text("عملیات انجام نشد. لطفاً ورودی و اتصال را بررسی کنید.",14,TEXT));});}});
        });
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==42 && resultCode==RESULT_OK && data!=null){selectedImage=data.getData();if(imageLabel!=null)imageLabel.setText("تصویر انتخاب شد");}
    }
    private void send() {
        if(busy || clone==null) return; String message=input.getText().toString().trim(); if(message.isEmpty()) return;
        final String current=cloneId; final boolean advanced=obedientMode; final JSONObject snapshot;
        try { snapshot=new JSONObject(clone.toString()); } catch(Exception e){toast("خواندن فضا ممکن نیست.");return;}
        busy=true; input.setEnabled(false);
        io.execute(()->{
            try {
                JSONObject answer=call(snapshot,message,current,advanced); String resultText=answer.optString("answer",""); if(resultText.isEmpty()) throw new Exception("empty response"); JSONArray notebooks=answer.optJSONArray("notebooks"); if(notebooks!=null && notebooks.length()>0) resultText+="\n\n"+notebooks.toString(2); final String reply=resultText;
                main.post(()->{ busy=false; if(!current.equals(cloneId)) return; try { JSONArray h=clone.getJSONArray("messages"); h.put(new JSONObject().put("role","user").put("content",message)); h.put(new JSONObject().put("role","assistant").put("content",reply)); save(); input.setText(""); input.setEnabled(true); renderMessages(); } catch(Exception e){input.setEnabled(true);toast("ذخیره پاسخ ممکن نیست.");} });
            } catch(Exception e) { main.post(()->{busy=false; if(current.equals(cloneId)){input.setEnabled(true);toast("ارتباط با سرویس برقرار نشد. دوباره تلاش کنید.");}}); }
        });
    }
    private JSONObject call(JSONObject state,String message,String owner,boolean advanced) throws Exception {
        JSONArray history=state.optJSONArray("messages"); JSONObject body=new JSONObject().put("message",message).put("history",history==null?new JSONArray():history).put("mode",advanced?"obedient":"normal").put("workspace_protocol",1);
        String memory=state.optString("memory",""); if(!memory.isEmpty()) body.put("message","اطلاعات فضای کار:\n"+memory+"\n\nدرخواست:\n"+message);
        for (int round=0; round<12; round++) {
            JSONObject response=transport(body); JSONArray pending=response.optJSONArray("workspace_pending");
            if(pending==null || pending.length()==0) return response;
            JSONArray trace=response.optJSONArray("workspace_trace");
            if(trace==null || pending.length()>16) throw new Exception("Invalid workspace response");
            for(int i=0;i<pending.length();i++) {
                JSONObject action=pending.getJSONObject(i); String id=action.getString("id");
                JSONObject result=executeWorkspace(owner,id,action.getString("name"),action.optJSONObject("arguments"));
                trace.put(new JSONObject().put("role","tool").put("tool_call_id",id).put("content",result.toString()));
            }
            body.put("workspace_trace",trace);
        }
        throw new Exception("Workspace tool limit reached");
    }
    private JSONObject executeWorkspace(String owner,String callId,String name,JSONObject args) {
        try {
            if(args==null || callId.isEmpty() || callId.length()>200) throw new Exception("Invalid arguments");
            if("workspace_create_clone".equals(name)) {
                String title=args.getString("name").trim(); if(title.isEmpty() || title.length()>120) throw new Exception("Invalid name");
                String child=UUID.nameUUIDFromBytes((owner+"/"+callId).getBytes(StandardCharsets.UTF_8)).toString();
                synchronized(this) {
                    File target=cloneFile(child);
                    if(target.exists()) {
                        JSONObject old=load(child); if(!owner.equals(old.optString("parent"))) throw new Exception("Workspace collision");
                    } else {
                        JSONObject item=new JSONObject().put("name",title).put("memory","").put("messages",new JSONArray()).put("parent",owner);
                        AtomicFile af=new AtomicFile(target); FileOutputStream out=af.startWrite();
                        try {out.write(item.toString().getBytes(StandardCharsets.UTF_8));af.finishWrite(out);} catch(Exception e) {af.failWrite(out);throw e;}
                    }
                }
                new WorkspaceFiles(getFilesDir(),child);
                return new JSONObject().put("ok",true).put("clone_id",child);
            }
            String target=args.optString("clone_id",owner); if(target.isEmpty()) target=owner;
            if(!target.equals(owner)) {JSONObject child=load(target); if(!owner.equals(child.optString("parent"))) throw new Exception("Workspace access denied");}
            WorkspaceFiles files=new WorkspaceFiles(getFilesDir(),target); String path=args.optString("path","");
            if("workspace_list".equals(name)) return new JSONObject().put("ok",true).put("entries",new JSONArray(files.list(path)));
            String encoding=args.optString("encoding","utf8"); if(!"utf8".equals(encoding) && !"base64".equals(encoding)) throw new Exception("Invalid encoding");
            if("workspace_read".equals(name)) {
                byte[] data=files.read(path); String value="base64".equals(encoding)?android.util.Base64.encodeToString(data,android.util.Base64.NO_WRAP):new String(data,StandardCharsets.UTF_8);
                return new JSONObject().put("ok",true).put("encoding",encoding).put("content",value);
            }
            if("workspace_write".equals(name)) {
                String content=args.getString("content"); byte[] data="base64".equals(encoding)?android.util.Base64.decode(content,android.util.Base64.DEFAULT):content.getBytes(StandardCharsets.UTF_8);
                files.write(path,data); return new JSONObject().put("ok",true).put("bytes",data.length);
            }
            throw new Exception("Unknown workspace operation");
        } catch(Exception e) {try{return new JSONObject().put("ok",false).put("error",e.getMessage()==null?"Workspace error":e.getMessage());}catch(Exception ignored){return new JSONObject();}}
    }
    private JSONObject transport(JSONObject body) throws Exception { return transport(body,null,false); }
    private JSONObject transport(JSONObject body,String endpoint,boolean get) throws Exception {
        byte[] data=body.toString().getBytes(StandardCharsets.UTF_8); Exception last=null;
        android.content.SharedPreferences prefs=getSharedPreferences("routing",MODE_PRIVATE);
        long now=System.currentTimeMillis();
        for(int i=0;i<config.length();i++) {
            if(prefs.getLong("cooldown_"+i,0)>now) continue;
            JSONObject entry=config.getJSONObject(i); HttpURLConnection c=null; updateService(i,"در حال پاسخ");
            try {
                URL base=new URL(entry.getString("url")); URL url=endpoint==null?base:new URL(base,"/"+endpoint); if(!"https".equals(url.getProtocol())) throw new IllegalArgumentException("HTTPS required");
                c=(HttpURLConnection)url.openConnection(); c.setInstanceFollowRedirects(false); c.setConnectTimeout(15000); c.setReadTimeout(90000); c.setRequestMethod(get?"GET":"POST"); c.setRequestProperty("User-Agent","AAICLapp/1.0"); c.setRequestProperty("Content-Type","application/json; charset=utf-8"); c.setRequestProperty("X-API-Key",entry.getString("key")); if(!get) {c.setDoOutput(true); c.setFixedLengthStreamingMode(data.length);
                try(java.io.OutputStream out=c.getOutputStream()) { out.write(data); }}
                int code=c.getResponseCode();
                if(code==429 || code==500 || code==502 || code==503 || code==504) {
                    long delay=60000; String retry=c.getHeaderField("Retry-After");
                    if(code==429 && retry!=null) try {delay=Math.max(1000,Math.min(86400000,Long.parseLong(retry.trim())*1000));} catch(NumberFormatException ignored) {}
                    prefs.edit().putLong("cooldown_"+i,System.currentTimeMillis()+delay).apply(); updateService(i,code==429?"محدود":"پاسخ نداد"); last=new Exception("service unavailable"); continue;
                }
                if(code<200 || code>=300) {updateService(i,"خطای درخواست"); throw new IllegalArgumentException("request rejected");}
                try(InputStream in=c.getInputStream()){JSONObject response=new JSONObject(read(in,8*1024*1024)); updateService(i,"پاسخ داد"); return response;}
            } catch(java.net.ConnectException | java.net.UnknownHostException e) {
                prefs.edit().putLong("cooldown_"+i,System.currentTimeMillis()+60000).apply(); updateService(i,"پاسخ نداد"); last=e;
            } catch(java.net.SocketTimeoutException e) { updateService(i,"زمان‌تمام شد"); throw e;
            } catch(Exception e) { updateService(i,"خطا"); throw e;
            } finally {if(c!=null)c.disconnect();}
        }
        throw last==null?new Exception("not configured or unavailable"):last;
    }

    @Override public void onBackPressed() { if(cloneId!=null && !busy) showHome(); else super.onBackPressed(); }
}
