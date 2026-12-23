package me.redlez.dragonruntime.internal;

import java.io.IOException;
import java.util.*;

/** Small dependency-free JSON parser for Mojang metadata. */
public final class Json {
    private Json() { }
    public static Object parse(String input) throws IOException { Parser p = new Parser(input); Object v = p.value(); p.ws(); if (!p.end()) throw p.error("Trailing content"); return v; }
    @SuppressWarnings("unchecked") public static Map<String,Object> object(Object v) { return v instanceof Map<?,?> ? (Map<String,Object>) v : Collections.emptyMap(); }
    @SuppressWarnings("unchecked") public static List<Object> array(Object v) { return v instanceof List<?> ? (List<Object>) v : Collections.emptyList(); }
    public static String string(Object v, String fallback) { return v instanceof String s ? s : fallback; }
    public static int integer(Object v, int fallback) { return v instanceof Number n ? n.intValue() : fallback; }
    public static long longValue(Object v, long fallback) { return v instanceof Number n ? n.longValue() : fallback; }
    public static boolean bool(Object v, boolean fallback) { return v instanceof Boolean b ? b : fallback; }
    public static Object get(Object obj, String key) { return object(obj).get(key); }

    private static final class Parser {
        private final String s; private int i;
        Parser(String s) { this.s = Objects.requireNonNull(s); }
        boolean end() { return i >= s.length(); }
        void ws() { while (!end() && Character.isWhitespace(s.charAt(i))) i++; }
        IOException error(String m) { return new IOException(m + " at character " + i); }
        Object value() throws IOException {
            ws(); if (end()) throw error("Unexpected end of JSON");
            return switch (s.charAt(i)) {
                case '{' -> objectValue(); case '[' -> arrayValue(); case '"' -> stringValue();
                case 't' -> literal("true", Boolean.TRUE); case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null); default -> numberValue();
            };
        }
        Object literal(String token, Object value) throws IOException { if (!s.startsWith(token, i)) throw error("Invalid token"); i += token.length(); return value; }
        Map<String,Object> objectValue() throws IOException {
            i++; LinkedHashMap<String,Object> map = new LinkedHashMap<>(); ws(); if (!end() && s.charAt(i)=='}') { i++; return map; }
            while (true) { ws(); if (end() || s.charAt(i)!='"') throw error("Expected object key"); String k=stringValue(); ws(); if (end() || s.charAt(i++)!=':') throw error("Expected ':'"); map.put(k,value()); ws(); if (end()) throw error("Unclosed object"); char c=s.charAt(i++); if(c=='}') return map; if(c!=',') throw error("Expected ',' or '}'"); }
        }
        List<Object> arrayValue() throws IOException {
            i++; ArrayList<Object> list=new ArrayList<>(); ws(); if(!end() && s.charAt(i)==']'){i++;return list;}
            while(true){list.add(value());ws();if(end())throw error("Unclosed array");char c=s.charAt(i++);if(c==']')return list;if(c!=',')throw error("Expected ',' or ']'");}
        }
        String stringValue() throws IOException {
            i++; StringBuilder b=new StringBuilder(); while(!end()){char c=s.charAt(i++);if(c=='"')return b.toString();if(c=='\\'){if(end())throw error("Bad escape");char e=s.charAt(i++);switch(e){case '"','\\','/'->b.append(e);case 'b'->b.append('\b');case 'f'->b.append('\f');case 'n'->b.append('\n');case 'r'->b.append('\r');case 't'->b.append('\t');case 'u'->{if(i+4>s.length())throw error("Bad unicode escape");try{b.append((char)Integer.parseInt(s.substring(i,i+4),16));}catch(NumberFormatException ex){throw error("Bad unicode escape");}i+=4;}default->throw error("Bad escape");}}else{if(c<0x20)throw error("Control character in string");b.append(c);}}throw error("Unclosed string");
        }
        Number numberValue() throws IOException {
            int start=i;if(!end()&&s.charAt(i)=='-')i++;while(!end()&&Character.isDigit(s.charAt(i)))i++;if(!end()&&s.charAt(i)=='.'){i++;while(!end()&&Character.isDigit(s.charAt(i)))i++;}if(!end()&&(s.charAt(i)=='e'||s.charAt(i)=='E')){i++;if(!end()&&(s.charAt(i)=='+'||s.charAt(i)=='-'))i++;while(!end()&&Character.isDigit(s.charAt(i)))i++;}
            if(start==i)throw error("Expected value");String n=s.substring(start,i);try{return n.contains(".")||n.contains("e")||n.contains("E")?Double.parseDouble(n):Long.parseLong(n);}catch(NumberFormatException e){throw error("Invalid number");}
        }
    }
}
