import java.io.*;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.regex.*;

/** Java 17 source-file CLI. No application dependencies and no automatic relevance judgments. */
public class EvalRunner {
    static final Set<String> VALID = Set.of("RESULTS","AI_CANDIDATES","NO_RESULTS","AMBIGUOUS","LOCAL_DEMO_RESULTS","NO_LIVE_SEARCH");
    record Question(String id, String query, List<String> reference) {}
    record Reply(int status, String body) {}
    interface Transport { Reply get(URI uri) throws Exception; }
    static Map<String,Object> obj(Object... pairs) {
        var out = new LinkedHashMap<String,Object>();
        for (int i=0;i<pairs.length;i+=2) out.put((String)pairs[i],pairs[i+1]);
        return out;
    }
    @SuppressWarnings("unchecked") static Map<String,Object> map(Object value) {
        if (!(value instanceof Map)) throw new IllegalArgumentException("預期 JSON object。");
        return (Map<String,Object>)value;
    }
    @SuppressWarnings("unchecked") static List<Object> list(Object value) {
        if (!(value instanceof List)) throw new IllegalArgumentException("預期 JSON array。");
        return (List<Object>)value;
    }
    static String str(Object value) {
        if (!(value instanceof String s)) throw new IllegalArgumentException("預期字串。");
        return s;
    }
    static Boolean judgment(Object value) {
        if (value != null && !(value instanceof Boolean)) throw new IllegalArgumentException("人工欄位只接受 true／false／null。");
        return (Boolean)value;
    }
    static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }
    static List<Question> questions(Path path) throws IOException {
        var rows = new LinkedHashMap<String,Question>();
        for (String line : Files.readAllLines(path,StandardCharsets.UTF_8)) {
            if (!line.strip().startsWith("|")) continue;
            String[] cells = line.split("(?<!\\\\)\\|",-1);
            if (cells.length<5 || !cells[1].strip().matches("[EZJRPOTA][0-9]{2}")) continue;
            String id=cells[1].strip(), query=cells[2].strip().replace("\\|","|");
            require(!query.isBlank(),"題目查詢不可空白："+id);
            var reference = new ArrayList<String>();
            for (int i=3;i<cells.length-1;i++) reference.add(cells[i].strip());
            require(rows.putIfAbsent(id,new Question(id,query,List.copyOf(reference)))==null,"重複題號："+id);
        }
        for (char group : "EZJRPOTA".toCharArray()) {
            int count="EZJRP".indexOf(group)>=0?6:5;
            for (int i=1;i<=count;i++) require(rows.containsKey(""+group+String.format(Locale.ROOT,"%02d",i)),"題庫缺少預期題號。");
        }
        require(rows.size()==45,"題庫必須恰有45題。");
        return List.copyOf(rows.values());
    }
    static URI endpoint(String base, String query) {
        URI uri=URI.create(base);
        require(Set.of("http","https").contains(uri.getScheme()) && uri.getHost()!=null
            && uri.getUserInfo()==null && uri.getQuery()==null && uri.getFragment()==null
            && (uri.getPath().isEmpty() || uri.getPath().equals("/")),"base 必須為 HTTP(S) origin，不能包含路徑／帳密／參數。");
        return uri.resolve("/api/search?q="+URLEncoder.encode(query,StandardCharsets.UTF_8)+"&limit=5");
    }
    static Transport http(int seconds) {
        require(seconds>=1 && seconds<=300,"timeout 須為1至300秒。");
        var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(seconds))
            .followRedirects(HttpClient.Redirect.NEVER).build();
        return uri -> {
            var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(seconds)).GET().build();
            var future=client.sendAsync(request,HttpResponse.BodyHandlers.ofByteArray());
            try {
                var response=future.get(seconds,TimeUnit.SECONDS);
                require(response.body().length<=8_000_000,"API 回應過大。");
                return new Reply(response.statusCode(),new String(response.body(),StandardCharsets.UTF_8));
            } finally { if (!future.isDone()) future.cancel(true); }
        };
    }
    static List<Object> formal(Map<String,Object> response) {
        var top=new ArrayList<Object>();
        for (Object value : list(response.get("results")).stream().limit(5).toList()) {
            var scored=map(value); var page=map(scored.get("result"));
            String url=str(page.get("url")), source=str(page.get("source"));
            Object seriesId=null;
            for (String key:List.of("seriesId","tmdbTvId","tvId")) if(page.get(key)!=null) {
                require(page.get(key) instanceof Number && new BigDecimal(page.get(key).toString()).signum()>0
                    && new BigDecimal(page.get(key).toString()).remainder(BigDecimal.ONE).signum()==0,"作品ID格式不符。");
                seriesId=page.get(key); break;
            }
            top.add(obj("rank",top.size()+1,"url",url,"seriesId",seriesId,
                "seriesIdNote",seriesId==null?"API 未提供逐筆作品 ID；未用預期答案推定。":null,
                "source",source,"title",page.get("title"),"score",scored.get("score")));
        }
        return top;
    }
    static Map<String,Object> observe(Question q, String base, Transport transport) throws InterruptedException {
        long start=System.nanoTime();
        var row=obj("observedAt",Instant.now().toString(),"id",q.id(),"query",q.query(),"httpStatus",null,"status",null,"measurementValid",false,
            "captureError",null,"formalTop5",List.of(),"aiCandidates",List.of(),"actor",null,"trace",List.of(),"diagnostics",null);
        try {
            Reply reply=transport.get(endpoint(base,q.query())); row.put("httpStatus",reply.status());
            if (reply.status()!=200) row.put("captureError","HTTP_ERROR");
            else {
                var response=map(Json.parse(reply.body()));
                row.put("formalTop5",formal(response));
                row.put("status",str(response.get("status")));
                row.put("aiCandidates",list(response.getOrDefault("aiCandidates",List.of())));
                row.put("actor",response.get("actor")); row.put("trace",response.getOrDefault("trace",List.of()));
                row.put("diagnostics",response.get("diagnostics")); row.put("apiResponse",response);
                row.put("measurementValid",VALID.contains(response.get("status")));
            }
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); throw e; }
        catch (Exception e) { row.put("captureError",e instanceof IllegalArgumentException?"INVALID_RESPONSE":"TRANSPORT_ERROR"); }
        row.put("elapsedMs",(System.nanoTime()-start)/1_000_000.0);
        return row;
    }
    static String sha(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
    static void writeNew(Path file, Object data) throws IOException {
        Files.writeString(file,Json.write(data)+"\n",StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW);
    }
    static void collect(Path queryFile, Path directory, String base, Map<String,Object> metadata, Transport transport) throws Exception {
        var qs=questions(queryFile); endpoint(base,"probe");
        Files.createDirectories(directory.toAbsolutePath().getParent()); Files.createDirectory(directory);
        var header=new LinkedHashMap<>(metadata);
        header.putAll(obj("schemaVersion",1,"runId",UUID.randomUUID().toString(),"startedAt",Instant.now().toString(),
            "baseUrl",base,"querySha256",sha(Files.readAllBytes(queryFile)),"queryCount",qs.size(),
            "questions",qs.stream().map(q->obj("id",q.id(),"query",q.query(),"reference",q.reference())).toList()));
        writeNew(directory.resolve("metadata.json"),header);
        // Flush each completed query so interrupted runs retain evidence. No retry or automatic resume.
        try (var writer=Files.newBufferedWriter(directory.resolve("observations.jsonl"),StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW)) {
            for (var q:qs) { writer.write(Json.write(observe(q,base,transport))); writer.newLine(); writer.flush(); }
        }
    }
    record Run(Map<String,Object> metadata, List<Map<String,Object>> rows) {}
    static Run readRun(Path directory) throws Exception {
        var header=map(Json.parse(Files.readString(directory.resolve("metadata.json"))));
        var qs=list(header.get("questions")); var rows=new ArrayList<Map<String,Object>>();
        for(String line:Files.readAllLines(directory.resolve("observations.jsonl"),StandardCharsets.UTF_8)) rows.add(map(Json.parse(line)));
        require(rows.size()==qs.size() && rows.size()==45,"本輪尚未完整收集45題，不能產生正式指標。");
        for(int i=0;i<rows.size();i++) {
            var q=map(qs.get(i)); var row=rows.get(i);
            require(Objects.equals(q.get("id"),row.get("id")) && Objects.equals(q.get("query"),row.get("query")),"原始輸出與題庫不符。");
        }
        return new Run(header,List.copyOf(rows));
    }
    static Map<String,Object> template(Run run) {
        return obj("runId",run.metadata().get("runId"),"cases",run.rows().stream().map(row -> obj(
            "id",row.get("id"),"query",row.get("query"),"includeMetrics",null,
            "formal",list(row.get("formalTop5")).stream().map(v-> {var r=map(v);return obj("rank",r.get("rank"),"url",r.get("url"),"relevant",null);}).toList(),
            "ai",list(row.get("aiCandidates")).stream().map(v->obj("candidate",map(v).get("candidate"),"correct",null)).toList(),
            "actorHit",null,"notes","")).toList());
    }
    static Double ratio(double numerator, int denominator) { return denominator==0?null:numerator/denominator; }
    static Map<String,Object> score(Run run, Map<String,Object> judgments) {
        require(Objects.equals(run.metadata().get("runId"),judgments.get("runId")),"人工標註不屬於這一輪 runId。");
        var byId=new HashMap<String,Map<String,Object>>();
        var ids=new HashSet<String>(); run.rows().forEach(r->ids.add(str(r.get("id"))));
        for(var v:list(judgments.get("cases"))) {
            var j=map(v); String id=str(j.get("id"));
            require(ids.contains(id) && byId.putIfAbsent(id,j)==null,"標註題號未知或重複："+id);
        }
        int valid=0, failures=0, empty=0, emptyWithAi=0, included=0, excluded=0, selectionPending=0, pending=0;
        int scored=0, hits=0, aiCorrect=0, aiJudged=0, aiPending=0, actorJudged=0, actorHits=0;
        double precisionSum=0, latency=0;
        var perQuery=new ArrayList<Object>();
        for(var row:run.rows()) {
            String id=str(row.get("id")); var pages=list(row.get("formalTop5")); var ai=list(row.get("aiCandidates"));
            var j=byId.get(id); Boolean include=null; int relevant=0; boolean complete=true;
            if(j!=null) {
                require(Objects.equals(row.get("query"),j.get("query")),"標註 query 不符："+id);
                include=judgment(j.get("includeMetrics"));
                var labels=list(j.get("formal")); require(labels.size()==pages.size(),"正式結果標註筆數不符："+id);
                for(int i=0;i<pages.size();i++) {
                    var p=map(pages.get(i)); var label=map(labels.get(i));
                    require(Objects.equals(p.get("url"),label.get("url")) && new BigDecimal(p.get("rank").toString()).compareTo(new BigDecimal(label.get("rank").toString()))==0,"標註 URL／名次不符："+id);
                    Boolean r=judgment(label.get("relevant")); complete &= r!=null; if(Boolean.TRUE.equals(r)) relevant++;
                }
                var aiLabels=list(j.get("ai")); require(aiLabels.size()==ai.size(),"AI 標註筆數不符："+id);
                for(int i=0;i<ai.size();i++) {
                    var label=map(aiLabels.get(i)); require(Objects.equals(map(ai.get(i)).get("candidate"),label.get("candidate")),"AI 候選不符："+id);
                    Boolean correct=judgment(label.get("correct")); if(correct==null) aiPending++; else {aiJudged++; if(correct) aiCorrect++;}
                }
                Boolean actorHit=judgment(j.get("actorHit")); if(actorHit!=null) {actorJudged++; if(actorHit)actorHits++;}
            } else aiPending+=ai.size();
            boolean usable=Boolean.TRUE.equals(row.get("measurementValid"));
            if(!usable) {failures++; perQuery.add(obj("id",id,"state","SERVICE_OR_CAPTURE_FAILURE")); continue;}
            valid++; latency+=((Number)row.get("elapsedMs")).doubleValue();
            if(pages.isEmpty()) empty++;
            boolean noAiPages=ai.stream().allMatch(a->list(map(a).getOrDefault("results",List.of())).isEmpty());
            if(pages.isEmpty() && noAiPages) emptyWithAi++;
            // Explicit corpus policy: out-of-scope and A05 are not positive retrieval questions.
            boolean mandatoryExclude=id.startsWith("O") || id.equals("A05");
            require(!mandatoryExclude || !Boolean.TRUE.equals(include),"範圍外／A05 不得加入正向分母："+id);
            String state;
            if(mandatoryExclude || Boolean.FALSE.equals(include)) {excluded++;state="EXCLUDED";}
            else if(include==null) {selectionPending++;state="PENDING_SELECTION";}
            else {included++;if(!complete){pending++;state="PENDING_RELEVANCE";} else {
                scored++;precisionSum+=relevant/5.0; if(relevant>0)hits++; state="SCORED";
            }}
            perQuery.add(obj("id",id,"state",state,"precisionAt5",state.equals("SCORED")?relevant/5.0:null,
                "hitAt5",state.equals("SCORED")?relevant>0:null));
        }
        boolean ready=selectionPending==0 && pending==0 && failures==0;
        return obj("runId",run.metadata().get("runId"),"metricDefinition","Formal top-5 only; fixed denominator 5; AI and actor areas separate.",
            "complete",ready,"attempted",run.rows().size(),"validResponses",valid,"failures",failures,
            "included",included,"excluded",excluded,"pendingSelection",selectionPending,"pendingRelevance",pending,
            "scoredQueries",scored,"precisionAt5",ready?ratio(precisionSum,scored):null,"hitRate",ready?ratio(hits,scored):null,
            "provisionalPrecisionAt5",ratio(precisionSum,scored),"provisionalHitRate",ratio(hits,scored),
            "formalZeroCount",empty,"zeroResultDenominator",valid,"zeroResultRate",ratio(empty,valid),
            "zeroWebIncludingAiCount",emptyWithAi,"zeroWebIncludingAiRate",ratio(emptyWithAi,valid),
            "meanLatencyMsValidResponses",ratio(latency,valid),"aiJudged",aiJudged,"aiPending",aiPending,
            "aiCandidateAccuracy",aiPending==0?ratio(aiCorrect,aiJudged):null,"provisionalAiCandidateAccuracy",ratio(aiCorrect,aiJudged),
            "actorJudged",actorJudged,"manualActorHitRate",ratio(actorHits,actorJudged),"perQuery",perQuery);
    }
    static Map<String,String> options(String[] args) {
        var options=new LinkedHashMap<String,String>();
        for(int i=1;i<args.length;i+=2) {
            require(i+1<args.length && args[i].startsWith("--"),"選項需為 --名稱 值。");
            require(options.putIfAbsent(args[i].substring(2),args[i+1])==null,"重複選項。");
        }
        return options;
    }
    public static void main(String[] args) throws Exception {
        if(args.length==0 || args[0].equals("help")) {
            System.out.println("run --mode fixture|live --provider NAME [--base http://localhost:8080] [--out evaluation/generated/RUN] [--revision SHA] [--model NAME] [--cache-note TEXT] [--queries evaluation/queries.md] [--timeout 90]\ntemplate --run DIR [--out FILE]\nscore --run DIR --judgments FILE（輸出 DIR/metrics.json，不寫 results.md）"); return;
        }
        var o=options(args);
        var allowed=switch(args[0]) {
            case "run" -> Set.of("mode","provider","base","out","revision","model","cache-note","queries","timeout");
            case "template" -> Set.of("run","out"); case "score" -> Set.of("run","judgments");
            default -> throw new IllegalArgumentException("未知命令。");
        };
        require(allowed.containsAll(o.keySet()),"有未知選項。");
        if(args[0].equals("run")) {
            require(Set.of("fixture","live").contains(o.getOrDefault("mode","")) && o.containsKey("provider"),"請明確指定 mode 與 provider。");
            Path out=Path.of(o.getOrDefault("out","evaluation/generated/"+UUID.randomUUID()));
            require(out.toAbsolutePath().normalize().startsWith(Path.of("evaluation/generated").toAbsolutePath().normalize()),"原始輸出必須放在 evaluation/generated/。");
            collect(Path.of(o.getOrDefault("queries","evaluation/queries.md")),out,o.getOrDefault("base","http://localhost:8080"),
                obj("declaredMode",o.get("mode"),"declaredProvider",o.get("provider"),"revision",o.getOrDefault("revision","未提供"),
                    "model",o.getOrDefault("model","未提供"),"cacheNote",o.getOrDefault("cache-note","未提供")),
                http(Integer.parseInt(o.getOrDefault("timeout","90"))));
            System.out.println("已收集45題："+out+"；尚未人工評分。");
        } else {
            require(o.containsKey("run"),"缺少 --run。"); Path dir=Path.of(o.get("run")); Run run=readRun(dir);
            if(args[0].equals("template")) writeNew(Path.of(o.getOrDefault("out",dir.resolve("judgments-template.json").toString())),template(run));
            else {
                require(o.containsKey("judgments"),"缺少 --judgments。");
                Path labels=Path.of(o.get("judgments")); Path output=dir.resolve("metrics.json");
                require(!labels.toAbsolutePath().normalize().equals(output.toAbsolutePath().normalize()),"不可覆寫人工標註。");
                Files.writeString(output,Json.write(score(run,map(Json.parse(Files.readString(labels)))))+"\n",StandardCharsets.UTF_8);
                System.out.println("已計算："+output+"；請查看 complete 與所有分母／待評數。");
            }
        }
    }

    /** Small strict JSON codec for the standalone JDK-only command; no application classpath needed. */
    static final class Json {
        final String s; int p;
        Json(String s) {this.s=s;}
        static Object parse(String s) {var j=new Json(s);Object v=j.value(0);j.ws();require(j.p==s.length(),"JSON 尾端有多餘內容。");return v;}
        void ws(){while(p<s.length() && " \n\r\t".indexOf(s.charAt(p))>=0)p++;}
        char take(){require(p<s.length(),"JSON 意外結束。");return s.charAt(p++);}
        boolean eat(char c){ws();if(p<s.length() && s.charAt(p)==c){p++;return true;}return false;}
        Object value(int depth){
            require(depth<100,"JSON 巢狀過深。");ws();require(p<s.length(),"缺少JSON值。");char c=s.charAt(p);
            if(c=='"')return string();
            if(c=='{'){p++;var m=new LinkedHashMap<String,Object>();if(eat('}'))return m;do{ws();require(p<s.length()&&s.charAt(p)=='"',"JSON key 須為字串。");String k=string();require(eat(':'),"缺少冒號。");require(!m.containsKey(k),"JSON key 重複。");m.put(k,value(depth+1));}while(eat(','));require(eat('}'),"缺少右大括號。");return m;}
            if(c=='['){p++;var a=new ArrayList<Object>();if(eat(']'))return a;do{a.add(value(depth+1));}while(eat(','));require(eat(']'),"缺少右中括號。");return a;}
            for(String token:List.of("true","false","null"))if(s.startsWith(token,p)){p+=token.length();return token.equals("null")?null:token.equals("true");}
            var matcher=Pattern.compile("-?(?:0|[1-9][0-9]*)(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?").matcher(s);matcher.region(p,s.length());
            require(matcher.lookingAt(),"JSON 數字格式不符。");p=matcher.end();return new BigDecimal(matcher.group());
        }
        String string(){
            require(take()=='"',"缺少字串。");var out=new StringBuilder();
            while(true){char c=take();if(c=='"')return out.toString();require(c>=32,"字串含控制字元。");
                if(c!='\\'){out.append(c);continue;}char e=take();switch(e){
                    case '"','\\','/' -> out.append(e);case 'b' -> out.append('\b');case 'f' -> out.append('\f');
                    case 'n' -> out.append('\n');case 'r' -> out.append('\r');case 't' -> out.append('\t');
                    case 'u' -> {require(p+4<=s.length(),"Unicode escape 不完整。");String hex=s.substring(p,p+4);require(hex.matches("[0-9a-fA-F]{4}"),"Unicode escape 不符。");out.append((char)Integer.parseInt(hex,16));p+=4;}
                    default -> throw new IllegalArgumentException("JSON escape 不符。");
                }
            }
        }
        static String write(Object v){
            if(v==null)return "null";if(v instanceof Boolean || v instanceof Number){require(!(v instanceof Double d)||Double.isFinite(d),"不可輸出非有限數字。");return v.toString();}
            if(v instanceof Map<?,?> m){var parts=new ArrayList<String>();m.forEach((k,val)->parts.add(write(k.toString())+":"+write(val)));return "{"+String.join(",",parts)+"}";}
            if(v instanceof Collection<?> a)return "["+String.join(",",a.stream().map(Json::write).toList())+"]";
            require(v instanceof String,"不支援的JSON值。");var out=new StringBuilder("\"");
            for(char c:((String)v).toCharArray()){if(c=='"'||c=='\\')out.append('\\').append(c);else if(c<32)out.append(String.format(Locale.ROOT,"\\u%04x",(int)c));else out.append(c);}return out.append('"').toString();
        }
    }
}
