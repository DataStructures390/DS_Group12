import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Offline checks with an injected transport. No HTTP client or listening socket is created. */
public class EvalRunnerChecks {
    interface Checked { void run() throws Exception; }
    static Runnable check(Checked c) {return ()->{try{c.run();}catch(Exception e){throw new AssertionError(e);}};}
    static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
    static void yes(boolean b){if(!b)throw new AssertionError("condition failed");}
    static void rejects(Checked c){try{c.run();}catch(Exception expected){return;}throw new AssertionError("Expected rejection");}
    static Map<String,Object> obj(Object... p){return EvalRunner.obj(p);}
    static Map<String,Object> page(int i){return obj("result",obj("url","https://page.example/"+i,"title","[假資料] 影集頁","source","FIXTURE"),"score",75);}
    static Map<String,Object> response(int count){return obj("status","RESULTS","results",java.util.stream.IntStream.range(0,count).mapToObj(EvalRunnerChecks::page).toList(),
        "aiCandidates",List.of(),"actor",obj("status","NOT_AN_ACTOR","series",List.of()),"trace",List.of(obj("stage","DONE")),
        "diagnostics",obj("webRequests",0,"snapshotHit",true));}
    static Map<String,Object> observation(String id,int n){try {var r=EvalRunner.observe(new EvalRunner.Question(id,"[假資料] 查詢",List.of()),"http://localhost:8080",u->new EvalRunner.Reply(200,EvalRunner.Json.write(response(n))));return r;} catch(InterruptedException e){throw new AssertionError(e);}}
    static EvalRunner.Run run(Map<String,Object> row){return new EvalRunner.Run(obj("runId","test-run"),List.of(row));}
    static Map<String,Object> labels(EvalRunner.Run run,Boolean include,Boolean... relevant){
        var labels=EvalRunner.template(run);var j=EvalRunner.map(EvalRunner.list(labels.get("cases")).get(0));j.put("includeMetrics",include);
        var formal=EvalRunner.list(j.get("formal"));for(int i=0;i<relevant.length;i++)EvalRunner.map(formal.get(i)).put("relevant",relevant[i]);return labels;
    }
    static double number(Map<String,Object> m,String key){return ((Number)m.get(key)).doubleValue();}
    static void withTemp(CheckedPath action) throws Exception {
        Path dir=Files.createTempDirectory("eval-check-");
        try {action.run(dir);} finally {try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(p);}}
    }
    interface CheckedPath {void run(Path dir) throws Exception;}
    public static Map<String,Runnable> cases(){
        var tests=new LinkedHashMap<String,Runnable>();
        tests.put("題庫45題與Unicode",check(()->{var qs=EvalRunner.questions(Path.of("evaluation/queries.md"));eq(45,qs.size());yes(qs.stream().anyMatch(q->q.query().equals("기묘한 이야기")));}));
        tests.put("題庫缺題／重複題拒絕",check(()->withTemp(dir->{String source=Files.readString(Path.of("evaluation/queries.md"));Path file=dir.resolve("q.md");
            Files.writeString(file,source.replaceFirst("\\| E01 ","| E99 "));rejects(()->EvalRunner.questions(file));
            Files.writeString(file,source+"\n| E01 | [假資料] 重複 | 無 | 無 |\n");rejects(()->EvalRunner.questions(file));})));
        tests.put("URL編碼與limit5",()->{var uri=EvalRunner.endpoint("http://localhost:8080","[假資料] 中文 & review?");yes(uri.toString().contains("%26"));yes(uri.toString().endsWith("&limit=5"));eq("/api/search",uri.getPath());});
        tests.put("無效base拒絕",check(()->{for(String base:List.of("file:///tmp/a","http://user@localhost","http://localhost/path","http://localhost/?key=a"))rejects(()->EvalRunner.endpoint(base,"q"));}));
        tests.put("只記正式前五筆且不猜SeriesID",()->{var row=observation("E01",7);eq(5,EvalRunner.list(row.get("formalTop5")).size());eq(null,EvalRunner.map(EvalRunner.list(row.get("formalTop5")).get(0)).get("seriesId"));});
        tests.put("保留API明示SeriesID",()->{var api=response(1);EvalRunner.map(EvalRunner.list(api.get("results")).get(0)).put("result",obj("url","https://page.example/1","source","FIXTURE","seriesId",900001));
            eq(900001,EvalRunner.formal(api).stream().map(EvalRunner::map).findFirst().get().get("seriesId"));});
        tests.put("保存AI演員trace請求數",check(()->{var api=response(1);api.put("aiCandidates",List.of(obj("candidate","[假資料] 候選","label","可能是：[假資料] 候選（AI 推測）","results",List.of(page(8)))));
            api.put("actor",obj("selectedPersonId",800001,"series",List.of(obj("tmdbTvId",900001,"name","[假資料] 作品"))));
            var row=EvalRunner.observe(new EvalRunner.Question("E01","[假資料] 查詢",List.of()),"http://localhost",u->new EvalRunner.Reply(200,EvalRunner.Json.write(api)));
            eq(1,EvalRunner.list(row.get("aiCandidates")).size());yes(row.get("actor")!=null);yes(row.get("trace")!=null);yes(row.get("diagnostics")!=null);yes(number(row,"elapsedMs")>=0);}));
        tests.put("HTTP錯誤不保存上游文字",check(()->{var row=EvalRunner.observe(new EvalRunner.Question("E01","[假資料] 查詢",List.of()),"http://localhost",u->new EvalRunner.Reply(429,"SECRET-TEST-KEY"));eq("HTTP_ERROR",row.get("captureError"));yes(!EvalRunner.Json.write(row).contains("SECRET"));eq(false,row.get("measurementValid"));}));
        tests.put("壞JSON回應不當空結果",check(()->{var row=EvalRunner.observe(new EvalRunner.Question("E01","[假資料] 查詢",List.of()),"http://localhost",u->new EvalRunner.Reply(200,"garbage"));eq("INVALID_RESPONSE",row.get("captureError"));eq(false,row.get("measurementValid"));}));
        tests.put("服務錯誤保留部分結果但不進零結果率",()->{var row=observation("E01",1);row.put("measurementValid",false);var r=run(row);var out=EvalRunner.score(r,labels(r,true,true));eq(1,out.get("failures"));eq(0,out.get("validResponses"));eq(null,out.get("zeroResultRate"));eq(false,out.get("complete"));});
        tests.put("傳輸錯誤不洩漏例外也不重試",check(()->{var calls=new AtomicInteger();var row=EvalRunner.observe(new EvalRunner.Question("E01","[假資料] 查詢",List.of()),"http://localhost",u->{calls.incrementAndGet();throw new java.io.IOException("SECRET-TEST-KEY");});eq(1,calls.get());eq("TRANSPORT_ERROR",row.get("captureError"));yes(!EvalRunner.Json.write(row).contains("SECRET"));}));
        tests.put("假Transport完整45題與逐筆留存",check(()->withTemp(dir->{var calls=new AtomicInteger();Path output=dir.resolve("run");
            EvalRunner.collect(Path.of("evaluation/queries.md"),output,"http://localhost",obj("declaredMode","fixture"),u->{calls.incrementAndGet();return new EvalRunner.Reply(200,EvalRunner.Json.write(response(1)));});
            eq(45,calls.get());var r=EvalRunner.readRun(output);eq(45,r.rows().size());var blank=EvalRunner.template(r);eq(45,EvalRunner.list(blank.get("cases")).size());
            for(var v:EvalRunner.list(blank.get("cases"))){var j=EvalRunner.map(v);eq(null,j.get("includeMetrics"));eq(null,j.get("actorHit"));eq(null,EvalRunner.map(EvalRunner.list(j.get("formal")).get(0)).get("relevant"));}
            rejects(()->EvalRunner.collect(Path.of("evaluation/queries.md"),output,"http://localhost",obj(),u->{throw new AssertionError("must not overwrite");}));
            Files.writeString(output.resolve("observations.jsonl"),"\n",StandardOpenOption.APPEND);rejects(()->EvalRunner.readRun(output));})));
        tests.put("單題HTTP失敗仍收集其餘45題",check(()->withTemp(dir->{var calls=new AtomicInteger();Path output=dir.resolve("run");
            EvalRunner.collect(Path.of("evaluation/queries.md"),output,"http://localhost",obj(),u->new EvalRunner.Reply(calls.incrementAndGet()==2?429:200,EvalRunner.Json.write(response(0))));
            var r=EvalRunner.readRun(output);eq(45,calls.get());eq(45,r.rows().size());eq("HTTP_ERROR",r.rows().get(1).get("captureError"));
            var out=EvalRunner.score(r,EvalRunner.template(r));eq(1,out.get("failures"));eq(44,out.get("zeroResultDenominator"));eq(false,out.get("complete"));})));
        tests.put("中斷留存先前題目且不假裝完成",check(()->withTemp(dir->{var calls=new AtomicInteger();Path output=dir.resolve("run");
            try {EvalRunner.collect(Path.of("evaluation/queries.md"),output,"http://localhost",obj(),u->{if(calls.incrementAndGet()==2)throw new InterruptedException();return new EvalRunner.Reply(200,EvalRunner.Json.write(response(0)));});throw new AssertionError();}
            catch(InterruptedException expected){yes(Thread.interrupted());}
            eq(1,Files.readAllLines(output.resolve("observations.jsonl")).size());rejects(()->EvalRunner.readRun(output));})));
        tests.put("五筆全相關P5與命中率1",()->{var r=run(observation("E01",5));var out=EvalRunner.score(r,labels(r,true,true,true,true,true,true));eq(1d,number(out,"precisionAt5"));eq(1d,number(out,"hitRate"));eq(true,out.get("complete"));});
        tests.put("只有兩筆仍除以5",()->{var r=run(observation("E01",2));var out=EvalRunner.score(r,labels(r,true,true,true));eq(0.4,number(out,"precisionAt5"));eq(1d,number(out,"hitRate"));});
        tests.put("空正式結果P5為0",()->{var r=run(observation("E01",0));var out=EvalRunner.score(r,labels(r,true));eq(0d,number(out,"precisionAt5"));eq(0d,number(out,"hitRate"));eq(1d,number(out,"zeroResultRate"));});
        tests.put("未評分不當不相關",()->{var r=run(observation("E01",1));var out=EvalRunner.score(r,labels(r,true,(Boolean)null));eq(null,out.get("precisionAt5"));eq(null,out.get("provisionalPrecisionAt5"));eq(1,out.get("pendingRelevance"));eq(false,out.get("complete"));});
        tests.put("未選分母保持未完成",()->{var r=run(observation("E01",0));var out=EvalRunner.score(r,labels(r,null));eq(1,out.get("pendingSelection"));eq(null,out.get("precisionAt5"));});
        tests.put("混合完整與未評只列暫時計分",()->{var a=observation("E01",1);var b=observation("E02",1);var r=new EvalRunner.Run(obj("runId","test-run"),List.of(a,b));var j=labels(r,true,true);EvalRunner.map(EvalRunner.list(j.get("cases")).get(1)).put("includeMetrics",true);
            var out=EvalRunner.score(r,j);eq(1,out.get("scoredQueries"));eq(0.2,number(out,"provisionalPrecisionAt5"));eq(null,out.get("precisionAt5"));});
        tests.put("範圍外及A05不進正向分母",check(()->{for(String id:List.of("O01","A05")){var r=run(observation(id,0));eq(1,EvalRunner.score(r,labels(r,null)).get("excluded"));rejects(()->EvalRunner.score(r,labels(r,true)));}}));
        tests.put("人工排除歧義題",()->{var r=run(observation("T01",1));var out=EvalRunner.score(r,labels(r,false));eq(1,out.get("excluded"));eq(null,out.get("precisionAt5"));});
        tests.put("標註runId不符拒絕",check(()->{var r=run(observation("E01",1));var j=labels(r,true,true);j.put("runId","other-run");rejects(()->EvalRunner.score(r,j));}));
        tests.put("標註URL或名次不符拒絕",check(()->{var r=run(observation("E01",1));var j=labels(r,true,true);EvalRunner.map(EvalRunner.list(EvalRunner.map(EvalRunner.list(j.get("cases")).get(0)).get("formal")).get(0)).put("url","https://other.example/");rejects(()->EvalRunner.score(r,j));}));
        tests.put("重複或未知標註拒絕",check(()->{var r=run(observation("E01",0));var j=labels(r,true);var row=EvalRunner.list(j.get("cases")).get(0);j.put("cases",List.of(row,row));rejects(()->EvalRunner.score(r,j));EvalRunner.map(row).put("id","E99");j.put("cases",List.of(row));rejects(()->EvalRunner.score(r,j));}));
        tests.put("人工欄位不能是字串或數字",check(()->{rejects(()->EvalRunner.judgment("false"));rejects(()->EvalRunner.judgment(0));}));
        tests.put("AI候選不混正式分數及空結果定義",()->{var row=observation("P01",0);row.put("aiCandidates",List.of(obj("candidate","[假資料] 候選","results",List.of(page(1)))));var r=run(row);var j=labels(r,true);
            EvalRunner.map(EvalRunner.list(EvalRunner.map(EvalRunner.list(j.get("cases")).get(0)).get("ai")).get(0)).put("correct",true);
            var out=EvalRunner.score(r,j);eq(0d,number(out,"precisionAt5"));eq(0d,number(out,"hitRate"));eq(1d,number(out,"zeroResultRate"));eq(0d,number(out,"zeroWebIncludingAiRate"));eq(1d,number(out,"aiCandidateAccuracy"));});
        tests.put("JSONUnicode控制字元與null往返",()->{var original=obj("中文","[假資料] 기묘한 이야기\n\t\\\"","null",null,"number",new java.math.BigDecimal("1.25"),"array",List.of(true,false));eq(original,EvalRunner.Json.parse(EvalRunner.Json.write(original)));});
        tests.put("JSON拒絕重複key與尾端垃圾",check(()->{for(String json:List.of("{\"x\":null,\"x\":1}","{} trailing","[1,]","01","\"bad\nstring\"","{\"x\":NaN}"))rejects(()->EvalRunner.Json.parse(json));}));
        return tests;
    }
    public static void main(String[] args){var tests=cases();tests.forEach((name,test)->test.run());System.out.println(tests.size()+" 個離線情境通過（合成資料，沒有品質評分）。");}
}
