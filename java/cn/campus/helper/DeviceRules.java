package cn.campus.helper;

final class DeviceRules {
    static String key(String ip,String mac){
        String raw=mac.replaceAll("[:-]","").toLowerCase(java.util.Locale.ROOT);
        return raw.matches("[a-f0-9]{12}")&&!raw.equals("000000000000")?"m"+raw:"i"+ip;
    }
    static boolean free(int count,boolean known){return known&&count==1;}
    static boolean due(long now,long last,int minutes){
        return last<=0||now<last||now-last>=minutes*60000L;
    }
    // Only the live dashboard's online table is eligible. Never match history or account logout.
    static final String SCRIPT="(function(target){"+
        "const text=e=>(e.textContent||'').trim(), tables=Array.from(document.querySelectorAll('table'));"+
        "for(const t of tables){let rows=Array.from(t.rows),h=rows.findIndex(r=>text(r).includes('上线时间')&&text(r).includes('终端类型')&&text(r).includes('操作')&&!text(r).includes('注销时间'));"+
        "if(h<0)continue;let headers=Array.from(rows[h].cells).map(e=>text(e).replace(/\\s/g,''));"+
        "let ip=headers.findIndex(x=>/IP地址/i.test(x)),mac=headers.findIndex(x=>/MAC/i.test(x)),start=headers.indexOf('上线时间'),type=headers.indexOf('终端类型');"+
        "if(Math.min(ip,mac,start,type)<0)continue;let list=[],links=[];"+
        "for(const r of rows.slice(h+1)){let c=Array.from(r.cells).map(text);"+
        "if(c.length===1){const cards=Array.from(r.cells[0].querySelectorAll?.('.card-view')||[]);"+
        "if(cards.length){const fields=new Map();for(const card of cards){"+
        "const k=card.querySelector('.title'),v=card.querySelector('.value');if(!k&&!v)continue;"+
        "if(!k||!v)return null;const label=text(k).replace(/\\s/g,'').replace(/[:：]$/,'');"+
        "if(fields.has(label))return null;fields.set(label,text(v));}"+
        "c=headers.map(x=>fields.get(x)||'');}}"+
        "if(c.length<2&&(!text(r)||/暂无|没有|无在线|无数据/.test(text(r))))continue;"+
        "if(!/^\\d{1,3}(\\.\\d{1,3}){3}$/.test(c[ip])||!c[start])return null;"+
        "let a=Array.from(r.querySelectorAll('a,button')).filter(e=>text(e)==='注销');"+
        "let d=[c[ip],c[mac]||'',c[start],c[type]||'',c[headers.indexOf('使用时长')]||'',c[headers.indexOf('使用流量')]||''];"+
        "list.push(d);if(target&&target.every((x,i)=>x===d[i])&&a.length===1)links.push(a[0]);}"+
        "if(!target)return list;if(links.length!==1)return false;links[0].click();return true;}return null;})";
}
