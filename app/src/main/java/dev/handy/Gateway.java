package dev.handy;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.cert.CertificateException;
import java.util.concurrent.ThreadLocalRandom;
import javax.net.ssl.*;
import org.json.*;

final class Gateway implements Agent.Model {
    interface Wait {void pause(long ms) throws InterruptedException;}
    static final class Failure extends IOException {
        final boolean temporary;
        final int seconds;
        Failure(String text,boolean temporary,int seconds){
            super(text);this.temporary=temporary;this.seconds=seconds;
        }
    }
    static Failure status(int n,String after){
        int delay=0;
        if(after!=null)try{
            delay=Math.max(0,Integer.parseInt(after.trim()));
        }catch(NumberFormatException ignored){
            try {
                long t=java.time.ZonedDateTime.parse(after,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();
                delay=(int)Math.max(0,(t-System.currentTimeMillis()+999)/1000);
            }catch(Exception invalid){}
        }
        String reason=n==401||n==403?"请检查密钥和模型权限":n==429?"渠道限流或额度不足":
            n==404?"请检查接口地址和模型":n==400?"请检查模型和请求参数":"渠道响应异常";
        return new Failure("HTTP "+n+" · "+reason+(delay>30?"，请稍后再试":""),
            delay<=30&&(n==408||n==429||n==500||n==502||n==503||n==504),delay);
    }
    static Failure classify(IOException e){
        if(e instanceof Failure)return (Failure)e;
        for(Throwable t=e;t!=null;t=t.getCause()){
            if(t instanceof CertificateException||t instanceof SSLPeerUnverifiedException||t instanceof java.security.cert.CertPathValidatorException)
                return new Failure("证书验证失败，已停止连接",false,0);
        }
        if(e instanceof SSLHandshakeException && !(e.getCause() instanceof EOFException))
            return new Failure("TLS 握手失败，请检查渠道或网络",false,0);
        return new Failure(e instanceof SocketTimeoutException?"连接或响应超时":"网络连接中断",
            e instanceof SocketException||e instanceof InterruptedIOException||e instanceof EOFException||
            e instanceof UnknownHostException||e instanceof SSLException,0);
    }
    private final Agent.Model transport;
    private final Wait wait;
    private final Agent.Log log;
    volatile HttpsURLConnection current;
    volatile boolean stopped;
    int calls;
    Gateway(Agent.Model test,Wait wait,Agent.Log log){transport=test;this.wait=wait;this.log=log;}
    Gateway(URL url,String key,String model,Agent.Log log){
        transport=h->request(url,key,model,h);wait=Thread::sleep;this.log=log;
    }
    void cancel(){
        stopped=true;
        HttpsURLConnection c=current;
        if(c!=null)new Thread(c::disconnect).start();
    }
    void check()throws InterruptedException{
        if(stopped||Thread.currentThread().isInterrupted())throw new InterruptedException();
    }
    public String reply(JSONArray history)throws Exception{
        for(int attempt=1;;attempt++){
            check();
            if(calls>=9)throw new IOException("达到本轮 9 次请求上限");
            calls++;
            try{
                String answer=transport.reply(history);
                check();
                if(answer==null||answer.trim().isEmpty())throw new Failure("渠道返回空内容",true,0);
                return answer;
            }catch(IOException e){
                check();
                Failure f=classify(e); if(f!=e)f.initCause(e);
                if(!f.temporary||attempt==3||calls>=9)throw f;
                long ms=Math.max(f.seconds*1000L,1000L*attempt)+ThreadLocalRandom.current().nextInt(350);
                log.show(f.getMessage()+" · "+((ms+999)/1000)+" 秒内重试 "+attempt+"/2");
                wait.pause(ms);
            }
        }
    }
    private String request(URL url,String key,String model,JSONArray history)throws Exception{
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        current=c;
        try{
            check();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(12000);c.setReadTimeout(60000);
            c.setRequestMethod("POST");c.setDoOutput(true);
            c.setRequestProperty("Content-Type","application/json");
            c.setRequestProperty("Authorization","Bearer "+key);
            byte[] body=new JSONObject().put("model",model).put("messages",history)
                .put("stream",false).put("max_tokens",3000).toString().getBytes(StandardCharsets.UTF_8);
            c.setFixedLengthStreamingMode(body.length);
            try(OutputStream out=c.getOutputStream()){out.write(body);}
            int status=c.getResponseCode();
            if(status!=200)throw status(status,c.getHeaderField("Retry-After"));
            try {
                JSONObject choice=new JSONObject(Agent.read(c.getInputStream(),180000)).getJSONArray("choices").getJSONObject(0);
                if("length".equals(choice.optString("finish_reason")))throw new Failure("回复被截断，请缩小任务",false,0);
                Object content=choice.getJSONObject("message").opt("content");
                return content instanceof String?(String)content:"";
            }catch(JSONException invalid){throw new Failure("渠道返回格式异常",true,0);}
        } finally {current=null;c.disconnect();}
    }
}
