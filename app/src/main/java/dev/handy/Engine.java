package dev.handy;

import org.mozilla.javascript.*;

final class Engine extends ContextFactory {
    private final long deadline = System.nanoTime()+1500000000L;
    private int left=500;
    protected void observeInstructionCount(Context cx,int n){
        if(--left<=0 || System.nanoTime()>deadline) throw new Limit();
    }
    static class Limit extends Error {}
    static String run(String js,String input) {
        if(js.length()>12000 || input.length()>24000) throw new IllegalArgumentException("输入过长");
        try {
            return new Engine().call(cx->{
                cx.setLanguageVersion(Context.VERSION_ES6);
                cx.setInterpretedMode(true);
                cx.setMaximumInterpreterStackDepth(100);
                cx.setInstructionObserverThreshold(10000);
                cx.setClassShutter(name->false);
                ScriptableObject env=cx.initSafeStandardObjects();
                Object fn=cx.evaluateString(env,"("+js+"\n)","skill",1,null);
                if(!(fn instanceof Function)) throw new IllegalArgumentException("需要一个 JS 函数");
                Object result=((Function)fn).call(cx,env,env,new Object[]{input});
                if(!(result instanceof CharSequence)) throw new IllegalArgumentException("请返回字符串");
                if(((CharSequence)result).length()>24000) throw new IllegalArgumentException("结果超过 24000 字符");
                return result.toString();
            });
        } catch(Limit e){throw new IllegalArgumentException("脚本执行超限");}
    }
}
