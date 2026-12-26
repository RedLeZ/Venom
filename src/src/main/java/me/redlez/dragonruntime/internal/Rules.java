package me.redlez.dragonruntime.internal;

import java.util.*;
import java.util.regex.Pattern;

public final class Rules {
    private Rules() { }
    public static boolean allowed(Object rulesValue, Map<String,Boolean> features) {
        List<Object> rules=Json.array(rulesValue); if(rules.isEmpty())return true;
        boolean allowed=false;
        for(Object raw:rules){Map<String,Object> rule=Json.object(raw);if(matches(rule,features))allowed="allow".equals(Json.string(rule.get("action"),"disallow"));}
        return allowed;
    }
    private static boolean matches(Map<String,Object> rule,Map<String,Boolean> features){
        Map<String,Object> os=Json.object(rule.get("os"));
        if(!os.isEmpty()){
            if(os.containsKey("name")&&!Platform.mojangName().equals(Json.string(os.get("name"),"")))return false;
            if(os.containsKey("arch")){String arch=System.getProperty("os.arch","");if(!Pattern.compile(Json.string(os.get("arch"),".*")).matcher(arch).matches())return false;}
            if(os.containsKey("version")){String v=System.getProperty("os.version","");if(!Pattern.compile(Json.string(os.get("version"),".*")).matcher(v).find())return false;}
        }
        Map<String,Object> required=Json.object(rule.get("features"));
        for(Map.Entry<String,Object> e:required.entrySet())if(!Objects.equals(features.getOrDefault(e.getKey(),false),Json.bool(e.getValue(),false)))return false;
        return true;
    }
}
