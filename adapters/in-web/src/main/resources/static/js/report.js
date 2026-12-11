/* Relatório executivo — renderer das 3 páginas (Fluxo, DORA, IA).

   Este arquivo só DESENHA. Faixas, cortes e a classificação de cada página chegam prontos de
   /api/reports/executive (data.report): aqui não existe limiar nenhum. Os textos de "O que
   melhorar" são frases de modelo preenchidas com os números recebidos — nada é inventado, e
   quando não há dado para uma frase ela simplesmente não aparece.

   Entrada (montada pelo index.html a partir da seleção atual):
     { node:{label,path}, freq, periodText, range,
       workTypes:[rótulos], containers:"all|containers|leaves", coverage:{pct}|null, generated,
       report, series:{chave:{labels:[iso],pts:[n]}}, flow, ai }
   O relatório é do nó, agregado: não há linha, ranking nem dado por pessoa. */
(function(){
  "use strict";
  const TIER={elite:{n:"Elite",c:"e",s:4},alto:{n:"Alto",c:"a",s:3},medio:{n:"Médio",c:"m",s:2},baixo:{n:"Baixo",c:"b",s:1}};
  const SCALE=["baixo","medio","alto","elite"];
  const NEXT={baixo:"medio",medio:"alto",alto:"elite"};
  const MES=["jan","fev","mar","abr","mai","jun","jul","ago","set","out","nov","dez"];
  const FREQ={
    "Diário":{read:"Leitura diária",prev:"dia anterior",withPrev:"com o dia anterior",many:"dias"},
    "Semanal":{read:"Leitura semanal",prev:"semana anterior",withPrev:"com a semana anterior",many:"semanas"},
    "Mensal":{read:"Leitura mensal",prev:"mês anterior",withPrev:"com o mês anterior",many:"meses"}};
  /* Como cada métrica é exibida — unidade e escala de apresentação, as mesmas do app (Cycle Time
     em horas, Lead Time de fluxo em dias, razões em %, deploys por dia). Não são limiares. */
  const SHOW={
    cycle_time:{u:"h",k:1,ex:"Do início do trabalho à entrega de um item (mediana)."},
    throughput:{u:"itens",k:1,d:0,count:true,ex:"Itens concluídos no período."},
    flow_efficiency:{u:"%",k:100,d:0,pp:true,ex:"Parte do tempo em que o item estava andando, e não parado."},
    flow_lead_time:{u:"dias",k:1/24,d:1,ex:"Do pedido registrado à entrega (mediana)."},
    deploy_freq:{u:"/dia",perDay:true,count:true,ex:"Quantas vezes por dia se publica em produção."},
    lead_time:{u:"h",k:1,ex:"Do primeiro commit até a mudança estar em produção."},
    cfr:{u:"%",k:100,d:0,pp:true,ex:"Parte das publicações que causou falha em produção."},
    mttr:{u:"h",k:1,ex:"Tempo para restabelecer o serviço depois de uma falha."},
    ai_share:{u:"%",k:100,d:0,pp:true,ex:"Parte dos commits feitos com assistência de IA."},
    ai_adoption:{u:"%",k:100,d:0,pp:true,ex:"Parte das pessoas com ao menos um commit com IA no período."},
    ai_impact:{u:"%",k:1,d:0,pp:true,ex:"Quanto os PRs com IA andam mais rápido que os sem IA."}};
  const PAGE={
    fluxo:{title:"Fluxo de entrega",area:"Fluxo",sample:"itens concluídos",
      rule:"Faixas do produto. Média das métricas classificadas, arredondada para baixo.",
      note:"Fluxo: faixas do produto, não benchmark de mercado"},
    dora:{title:"Entrega em produção (DORA)",area:"DORA",sample:"deploys",
      rule:"Faixas do benchmark DORA do produto. Média das métricas classificadas, arredondada para baixo.",
      note:"DORA: faixas do catálogo de métricas do produto"},
    ia:{title:"Inteligência Artificial",area:"IA",sample:"commits",
      rule:"Faixas do produto. Medem adoção e efeito da ferramenta, não desempenho do time.",
      note:"IA: faixas do produto; maturidade de adoção, não desempenho"}};

  const esc=(s)=>String(s==null?"":s).replace(/[&<>"]/g,ch=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;"}[ch]));
  const fin=(v)=>typeof v==="number"&&isFinite(v);
  function num(v,d){
    if(!fin(v))return "—";
    if(d==null){const a=Math.abs(v);d=a>=20?0:a>=1?1:(a===0?0:2);}
    return v.toLocaleString("pt-BR",{minimumFractionDigits:0,maximumFractionDigits:d});
  }
  const withUnit=(txt,u)=>txt+(u==="%"||u.charAt(0)==="/"?"":" ")+u;

  /* ---------- valores na escala de exibição ---------- */
  function daysOf(isoDate,freq){
    if(freq==="Semanal")return 7;
    if(freq!=="Mensal")return 1;
    const p=String(isoDate||"").split("-").map(Number);
    return p.length>=2&&p[0]&&p[1]?new Date(Date.UTC(p[0],p[1],0)).getUTCDate():30;
  }
  function shown(m,data){
    const cfg=SHOW[m.key]||{u:m.unit,k:1};
    const days=data.report.periodDays>0?data.report.periodDays:1;
    const k=cfg.perDay?1/days:cfg.k;
    const ser=(data.series||{})[m.key]||{pts:[],labels:[]};
    let pts=ser.pts.map((v,i)=>cfg.perDay?v/daysOf(ser.labels[i],data.freq):v*cfg.k);
    let labels=ser.labels.slice();
    if(pts.length>12){pts=pts.slice(-12);labels=labels.slice(-12);}
    const bands=m.bands?{elite:m.bands.elite*k,alto:m.bands.alto*k,medio:m.bands.medio*k}:null;
    // Contagem de um período em andamento é parcial: não entra em comparação de evolução.
    // Sem nenhum item por trás, o zero de uma mediana ou razão é ausência de medida, não um valor.
    const empty=!cfg.count&&m.grading!=="graded"&&m.sample===0;
    return {cfg,cur:m.value*k,pts,labels,bands,higher:m.direction==="higher_better",empty,
      reference:m.reference==null?null:m.reference*k,partial:!!(cfg.count&&data.report.inProgress)};
  }
  const v2=(x,cfg)=>withUnit(num(x,cfg.d),cfg.u);

  /* ---------- peças ---------- */
  function chip(m){
    if(m.tier&&TIER[m.tier])return '<span class="tier '+TIER[m.tier].c+'">'+TIER[m.tier].n+'</span>';
    if(m.grading==="no_comparison")return '<span class="tier n">sem comparação</span>';
    return '<span class="tier n">amostra pequena</span>';
  }
  function badge(p){
    if(p.badge&&TIER[p.badge])return '<span class="tier xl '+TIER[p.badge].c+'">'+TIER[p.badge].n+'</span>';
    return '<span class="tier xl n">Amostra insuficiente</span>';
  }
  function scale(p){
    return '<span class="esc" aria-hidden="true">'+SCALE.map(k=>'<i class="'+TIER[k].c+(k===p.badge?" on":"")+'">'+TIER[k].n+'</i>').join("")+'</span>';
  }
  const ARROW_UP="M6 10V2M2.5 5.5 6 2l3.5 3.5",ARROW_DOWN="M6 2v8M2.5 6.5 6 10l3.5-3.5";
  function delta(m,s,prevWord){
    if(s.empty)return '<span class="dl2" style="margin:0">sem itens no período</span>';
    if(m.changePct==null)return '<span class="dl2" style="margin:0">sem comparação com o período anterior</span>';
    const pct=m.changePct;
    if(Math.abs(pct)<0.05||m.sentiment==="neutral")return '<span class="dl">estável</span><span class="dl2">vs. '+prevWord+'</span>';
    let txt=num(Math.abs(pct),1)+"%";
    if(s.cfg.pp&&pct>-100){const prev=s.cur/(1+pct/100);if(fin(prev))txt=num(Math.abs(s.cur-prev),1)+" p.p.";}
    const good=m.sentiment==="good";
    return '<span class="dl '+(good?"bom":"ruim")+'"><svg width="14" height="14" viewBox="0 0 12 12" aria-hidden="true"><path d="'+(pct>0?ARROW_UP:ARROW_DOWN)+'" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>'+txt+' <b>'+(good?"melhor":"pior")+'</b></span><span class="dl2">vs. '+prevWord+'</span>';
  }
  /* Variação entre o primeiro e o último ponto da série; rel é a variação relativa já orientada
     (positivo = melhorou), usada para escolher as frases de "O que melhorar". */
  function span(s){
    // Parte do primeiro período COM dado: um zero no começo da série é ausência de medida (o nó
    // ainda não tinha eventos), e medir a partir dele inventaria uma evolução que não houve.
    if(s.partial)return null;
    const first=s.pts.findIndex(v=>v>0);
    if(first<0)return null;
    const p=s.pts.slice(first);if(p.length<3)return null;
    const a=p[0],b=p[p.length-1];
    // O mesmo vale para o fim: mediana ou razão em zero no último período é período sem itens.
    if(!s.cfg.count&&(s.empty||!(b>0)))return null;
    if(s.cfg.pp){const ch=b-a;if(Math.abs(ch)<0.5)return null;
      return {txt:num(Math.abs(ch),0)+" p.p.",up:ch>0,good:(ch>0)===s.higher,rel:Math.abs(ch)/a*100,from:a,to:b,n:p.length};}
    const ch=(b-a)/a*100;if(Math.abs(ch)<0.5)return null;
    return {txt:num(Math.abs(ch),0)+"%",up:ch>0,good:(ch>0)===s.higher,rel:Math.abs(ch),from:a,to:b,n:p.length};
  }
  function spanCaption(s,f){
    if(s.partial)return '<span>último período parcial</span>';
    const y=span(s);if(!y)return "";
    return '<span class="'+(y.good?"bom":"ruim")+'">'+(y.up?"+":"−")+y.txt+" em "+y.n+" "+f.many+'</span>';
  }
  function axisLabel(isoDate,freq){
    const p=String(isoDate||"").split("-");if(p.length<3)return "";
    return freq==="Mensal"?MES[(+p[1]||1)-1]:p[2]+"/"+p[1];
  }
  /* O corte da próxima faixa, quando a métrica tem faixa e ainda não é Elite. */
  function nextCut(m,s){
    if(!m.tier||!s.bands||!NEXT[m.tier])return null;
    const to=NEXT[m.tier];
    return {tier:TIER[to].n,value:s.bands[to]};
  }
  function chart(m,s,data,H){
    const W=408,L=8,R=8,T=46,B=26,pts=s.pts,n=pts.length;
    if(!n||!pts.some(v=>v>0))return '<p class="vz">Sem dados nos períodos anteriores.</p>';
    const top=Math.max.apply(null,pts);
    const cut=nextCut(m,s);
    let mx=top*1.18;
    const drawCut=cut&&fin(cut.value)&&cut.value>0&&cut.value<=top*3;
    if(drawCut)mx=Math.max(mx,cut.value*1.1);
    const iw=W-L-R,ih=H-T-B,step=iw/n,bw=Math.min(18,step*0.6);
    const y=(v)=>T+ih*(1-Math.max(0,v)/mx);
    let o='<svg viewBox="0 0 '+W+' '+H+'" role="img" aria-label="'+esc(m.label)+": evolução em "+n+" períodos; último valor "+esc(v2(pts[n-1],s.cfg))+'">';
    o+='<line x1="'+L+'" x2="'+(W-R)+'" y1="'+y(0).toFixed(1)+'" y2="'+y(0).toFixed(1)+'" stroke="#C9CFC9"/>';
    if(cut){
      if(drawCut){const yy=y(cut.value).toFixed(1);o+='<line x1="'+L+'" x2="'+(W-R)+'" y1="'+yy+'" y2="'+yy+'" stroke="#15803D" stroke-width="1.5" stroke-dasharray="5 5"/>';}
      o+='<line x1="'+L+'" x2="'+(L+26)+'" y1="12" y2="12" stroke="#15803D" stroke-width="1.5" stroke-dasharray="5 5"/><text x="'+(L+34)+'" y="16" class="thr">Faixa '+cut.tier+": "+(s.higher?"a partir de ":"até ")+esc(v2(cut.value,s.cfg))+'</text>';
    }
    const every=data.freq==="Mensal"?1:2;
    for(let i=0;i<n;i++){
      const v=pts[i],cx=L+step*i+step/2,hh=Math.max(2,y(0)-y(v)),last=i===n-1;
      o+='<rect x="'+(cx-bw/2).toFixed(1)+'" y="'+(y(0)-hh).toFixed(1)+'" width="'+bw.toFixed(1)+'" height="'+hh.toFixed(1)+'" rx="'+Math.min(bw/2,hh/2).toFixed(1)+'" fill="'+(last?"#0B0F0B":"#C3CAC3")+'"/>';
      if((n-1-i)%every===0)o+='<text x="'+cx.toFixed(1)+'" y="'+(H-6)+'" text-anchor="middle"'+(last?' class="on"':'')+'>'+esc(axisLabel(s.labels[i],data.freq))+'</text>';
      if(last&&!s.empty)o+='<text x="'+Math.min(cx,W-R-22).toFixed(1)+'" y="'+(y(0)-hh-7).toFixed(1)+'" text-anchor="middle" class="vl on" stroke="#fff" stroke-width="4" stroke-linejoin="round" paint-order="stroke">'+esc(num(v,s.cfg.d))+'</text>';
    }
    return o+'</svg>';
  }
  function explain(m,s,data,pg){
    const min=data.report.minSample;
    if(m.key==="throughput"){
      const ref=s.reference!=null?num(s.reference,1)+" itens":"sem histórico";
      if(m.grading==="small_sample")return "Sem faixa: a mediana dos "+data.report.referencePeriods+" períodos anteriores ("+ref+") é pequena demais para comparar.";
      return s.cfg.ex+" Faixa relativa à mediana dos "+data.report.referencePeriods+" períodos anteriores ("+ref+(data.report.inProgress?", proporcional aos "+data.report.elapsedDays+" dias decorridos":"")+").";
    }
    if(m.grading==="small_sample"){
      const what=m.key==="ai_impact"?"PRs":pg.sample;
      return "Amostra pequena: "+num(m.sample,0)+" "+what+" no período (mínimo "+min+"). Fica fora da classificação.";
    }
    if(m.grading==="no_comparison")return "Só há PRs de um dos lados (com ou sem IA) no período: não há o que comparar.";
    return s.cfg.ex;
  }
  function card(m,s,data,pg,f){
    return '<article class="kc"><header><h3>'+esc(m.label)+'</h3>'+chip(m)+'</header>'+
      '<p class="v">'+(s.empty?"—":esc(num(s.cur,s.cfg.d))+'<span>'+esc(s.cfg.u)+'</span>')+'</p>'+
      '<p class="d">'+delta(m,s,data.range?"intervalo anterior":f.prev)+'</p>'+
      '<p class="ex">'+esc(explain(m,s,data,pg))+'</p></article>';
  }
  function figure(m,s,data,f,H){
    return '<figure class="gc"><figcaption><b>'+esc(m.label)+'</b>'+spanCaption(s,f)+'</figcaption>'+chart(m,s,data,H)+'</figure>';
  }

  /* ---------- IA: com × sem IA (a série que o painel de IA já mostra) ---------- */
  function cohorts(data){
    const a=((data.ai||{}).cycleWithAi||[]).slice(-12),b=((data.ai||{}).cycleWithoutAi||[]).slice(-12);
    const lab=(((data.series||{}).ai_share||{}).labels||[]).slice(-a.length);
    return {withAi:a,without:b,labels:lab};
  }
  function cohortCard(c){
    const a=c.withAi[c.withAi.length-1],b=c.without[c.without.length-1];
    const has=a>0||b>0;
    return '<article class="kc"><header><h3>Cycle time: com IA × sem IA</h3></header>'+
      '<p class="v">'+(a>0?esc(num(a)):"—")+'<span>h com IA</span></p>'+
      '<p class="d"><span class="dl2" style="margin:0">'+(b>0?esc(num(b))+" h sem IA":"sem PRs sem IA")+' · horas por pull request</span></p>'+
      '<p class="ex">'+(has?"É desta diferença que sai o “cycle time mais rápido com IA”.":"Sem pull requests concluídos no período.")+'</p></article>';
  }
  function cohortFigure(c,data,H){
    const W=408,L=8,R=8,T=46,B=26,n=Math.min(c.withAi.length,c.without.length);
    const cap='<figcaption><b>Horas por PR</b><span class="lg"><i style="background:#15803D"></i>com IA<i style="background:#C3CAC3"></i>sem IA</span></figcaption>';
    const all=c.withAi.concat(c.without);
    if(!n||!all.some(v=>v>0))return '<figure class="gc">'+cap+'<p class="vz">Sem dados nos períodos anteriores.</p></figure>';
    const mx=Math.max.apply(null,all)*1.18,iw=W-L-R,ih=H-T-B,step=iw/n,y=(v)=>T+ih*(1-Math.max(0,v)/mx);
    const every=data.freq==="Mensal"?1:2;
    let o='<svg viewBox="0 0 '+W+' '+H+'" role="img" aria-label="Horas por pull request com e sem IA em '+n+' períodos"><line x1="'+L+'" x2="'+(W-R)+'" y1="'+y(0).toFixed(1)+'" y2="'+y(0).toFixed(1)+'" stroke="#C9CFC9"/>';
    for(let i=0;i<n;i++){
      const cx=L+step*i+step/2;
      [[c.withAi[i],"#15803D"],[c.without[i],"#C3CAC3"]].forEach((p,k)=>{
        if(!(p[0]>0))return;
        const hh=Math.max(2,y(0)-y(p[0]));
        o+='<rect x="'+(cx-10+k*11).toFixed(1)+'" y="'+(y(0)-hh).toFixed(1)+'" width="9" height="'+hh.toFixed(1)+'" rx="'+Math.min(4.5,hh/2).toFixed(1)+'" fill="'+p[1]+'"/>';});
      if((n-1-i)%every===0)o+='<text x="'+cx.toFixed(1)+'" y="'+(H-6)+'" text-anchor="middle"'+(i===n-1?' class="on"':'')+'>'+esc(axisLabel(c.labels[i],data.freq))+'</text>';
    }
    return '<figure class="gc">'+cap+o+'</svg></figure>';
  }
  /* O impacto não tem série própria na API: é derivado, ponto a ponto, das duas coortes — a mesma
     conta do card (quanto o ciclo com IA é menor que o sem IA). */
  function impactSeries(c){
    const n=Math.min(c.withAi.length,c.without.length),pts=[];
    for(let i=0;i<n;i++){const a=c.withAi[i],b=c.without[i];pts.push(a>0&&b>0?(b-a)/b*100:0);}
    return {pts,labels:c.labels.slice(0,n)};
  }

  /* ---------- Fluxo: maiores impedimentos, em horas somadas no período ---------- */
  function impediments(data){
    const imp=(data.flow||{}).impediments;
    const head='<h2>Maiores impedimentos<small>horas somadas nos itens do período</small></h2>';
    if(!imp||!(imp.items>0))return '<section class="imp">'+head+'<p class="vz">Nenhum item concluído com espera medida no período: não há impedimento a mostrar.</p></section>';
    const total=imp.populationHours||0;
    const hrs=(sl)=>sl.share/100*total;
    const slices=imp.slices||[];
    const queue=slices.find(s=>s.key==="queue");
    const reasons=slices.filter(s=>s.key!=="queue").slice().sort((a,b)=>b.share-a.share);
    const cob='<p class="cob">'+num(imp.itemsWithSignal,0)+" de "+num(imp.items,0)+" itens com sinal de impedimento · "+num(total)+" h de espera somadas no período</p>";
    if(!(imp.itemsWithSignal>0)||!reasons.length){
      return '<section class="imp">'+head+'<p class="vz">Nenhum item do período tem impedimento declarado. As '+num(total)+' h de espera somadas são fila do board: item parado sem motivo marcado.</p>'+cob+'</section>';
    }
    const top=reasons.slice(0,5),rest=reasons.slice(5);
    const rows=top.map(r=>({label:r.label,share:r.share}));
    if(rest.length)rows.push({label:"Outros ("+rest.length+")",share:rest.reduce((a,r)=>a+r.share,0)});
    const max=Math.max.apply(null,rows.map(r=>r.share).concat(queue?[queue.share]:[]))||1;
    const li=(r,cls)=>'<li'+(cls?' class="'+cls+'"':'')+'><span class="nm">'+esc(r.label)+'</span><span class="tr"><i style="width:'+Math.max(1.5,r.share/max*100).toFixed(1)+'%"></i></span><span class="h">'+num(hrs(r))+' h</span><span class="p">'+num(r.share,r.share<10?1:0)+'%</span></li>';
    return '<section class="imp">'+head+'<ul>'+rows.map(r=>li(r)).join("")+(queue?li({label:"Fila do board (sem motivo)",share:queue.share},"fila"):"")+'</ul>'+cob+'</section>';
  }

  /* ---------- "O que melhorar": frases de modelo, só com números recebidos ---------- */
  function improve(page,rows,data,f){
    const out=[];
    const graded=rows.filter(r=>r.m.tier&&TIER[r.m.tier]);
    // 1. A métrica de pior faixa e a distância até a próxima.
    let worst=null;
    graded.forEach(r=>{if(!worst||TIER[r.m.tier].s<TIER[worst.m.tier].s)worst=r;});
    if(worst&&worst.m.tier!=="elite"){
      const cut=nextCut(worst.m,worst.s),cfg=worst.s.cfg;
      if(cut&&fin(cut.value)){
        const gap=Math.abs(worst.s.cur-cut.value);
        const dist=cfg.pp?num(gap,gap<10?1:0)+" p.p.":withUnit(num(gap,cfg.d),cfg.u);
        const via=worst.m.basis==="own_median"?" (mediana própria de "+num(worst.s.reference,1)+" itens)":"";
        out.push([worst.m.label+" está na faixa "+TIER[worst.m.tier].n+".",
          "Está em "+v2(worst.s.cur,cfg)+"; a faixa "+cut.tier+(worst.s.higher?" começa em ":" vai até ")+v2(cut.value,cfg)+via+". "+(worst.s.higher?"Faltam ":"É preciso reduzir ")+dist.replace(/\.$/,"")+"."]);
      }
    }
    // 2. A maior piora entre o primeiro e o último dos períodos do gráfico, em outra métrica que
    //    não a do item 1 (que já foi dita).
    // Só entram métricas classificadas: de um número que a página chamou de amostra pequena não
    // se tira conclusão de tendência.
    const moves=graded.map(r=>({r,y:span(r.s)})).filter(x=>x.y);
    const fell=moves.filter(x=>!x.y.good&&x.r!==worst).sort((a,b)=>b.y.rel-a.y.rel)[0];
    if(fell&&fell.y.rel>=5){
      out.push([fell.r.m.label+" piorou "+fell.y.txt+" em "+fell.y.n+" "+f.many+".",
        "Foi de "+v2(fell.y.from,fell.r.s.cfg)+" para "+v2(fell.y.to,fell.r.s.cfg)+" entre o primeiro e o último período do gráfico."]);
    }
    // 3. Fluxo: a espera e o principal motivo declarado. DORA/IA: o que manter.
    if(page.key==="fluxo"){
      const wait=((data.flow||{}).phases||[]).find(p=>p.key==="waiting_time");
      const imp=(data.flow||{}).impediments;
      if(wait&&wait.sharePct>0){
        const top=imp&&imp.itemsWithSignal>0?(imp.slices||[]).filter(s=>s.key!=="queue"&&s.key!=="?").sort((a,b)=>b.share-a.share)[0]:null;
        out.push([num(wait.sharePct,0)+"% do ciclo de um item é espera.",
          top?"Principal motivo declarado: "+top.label+", com "+num(top.share/100*(imp.populationHours||0))+" h no período ("+num(top.share,top.share<10?1:0)+"% da espera)."
             :"Nenhum item do período tem motivo de impedimento declarado: a espera é fila do board. Marcar o motivo no item mostra onde agir."]);
      }
    }else{
      const best=moves.filter(x=>x.y.good&&x.y.rel>=5).sort((a,b)=>b.y.rel-a.y.rel)[0];
      if(best)out.push(["Manter: "+best.r.m.label+" melhorou "+best.y.txt+" em "+best.y.n+" "+f.many+".",
        "Foi de "+v2(best.y.from,best.r.s.cfg)+" para "+v2(best.y.to,best.r.s.cfg)+"."]);
    }
    if(!out.length&&graded.length&&graded.every(r=>r.m.tier==="elite"))
      out.push(["Todas as métricas classificadas estão na faixa Elite.","Não há piora relevante nos períodos do gráfico. Manter a prática atual."]);
    const head='<h2>O que melhorar, por ordem de impacto</h2>';
    if(!out.length)return '<section class="mel">'+head+'<p class="vz">Sem recomendação para este período: não há dados suficientes para preencher as frases.</p></section>';
    return '<section class="mel">'+head+'<ol>'+out.slice(0,3).map(b=>'<li><b>'+esc(b[0])+'</b><span>'+esc(b[1])+'</span></li>').join("")+'</ol></section>';
  }

  /* ---------- página ---------- */
  function metaLine(page,data,f){
    const parts=[];
    const filtered=(data.workTypes&&data.workTypes.length)||data.containers!=="all";
    if(page.key==="dora"){
      if(filtered)parts.push("DORA não filtra por tipo de trabalho nem por itens");
    }else{
      parts.push("Tipo de trabalho: "+(data.workTypes&&data.workTypes.length?data.workTypes.join(", "):"todos"));
      parts.push("Itens: "+({all:"Features e Tasks",containers:"Features",leaves:"Tasks"}[data.containers]||"Features e Tasks"));
    }
    parts.push("Comparação "+(data.range?"com o intervalo anterior":f.withPrev));
    if(data.coverage&&fin(data.coverage.pct))parts.push("Cobertura de atribuição: "+num(data.coverage.pct,0)+"% dos eventos carregados");
    parts.push("Gerado em "+data.generated);
    return parts.map(esc).join(" · ");
  }
  function pageHtml(page,i,data){
    const pg=PAGE[page.key],f=FREQ[data.freq]||FREQ.Mensal;
    const H=page.key==="fluxo"?196:316;
    const rows=page.metrics.map(m=>({m,s:shown(m,data)}));
    let cards=rows.map(r=>card(r.m,r.s,data,pg,f)).join("");
    let figs=rows.map(r=>figure(r.m,r.s,data,f,H)).join("");
    if(page.key==="ia"){
      const c=cohorts(data);
      // O gráfico do impacto usa a série derivada das coortes.
      const imp=rows.find(r=>r.m.key==="ai_impact");
      if(imp){const sr=impactSeries(c);imp.s.pts=sr.pts;imp.s.labels=sr.labels;
        figs=rows.map(r=>figure(r.m,r.s,data,f,H)).join("");}
      cards+=cohortCard(c);figs+=cohortFigure(c,data,H);
    }
    const small=page.metrics.some(m=>m.grading==="small_sample");
    const warn=small?'<p class="aviso">'+(data.freq==="Diário"?"Leitura diária: a amostra de um dia é pequena. ":"Amostra pequena no período. ")+"Métricas com menos de "+data.report.minSample+" "+esc(pg.sample)+" ficam sem faixa e fora da classificação.</p>":"";
    const path=data.node.path?esc(data.node.path)+' <svg width="9" height="12" viewBox="0 0 9 12" aria-hidden="true"><path d="M2.5 2 6.5 6l-4 4" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg> ':"";
    const bottom=page.key==="fluxo"
      ?'<div class="baixo duo">'+improve(page,rows,data,f)+impediments(data)+'</div>'
      :'<div class="baixo">'+improve(page,rows,data,f)+'</div>';
    return '<section class="pg" aria-label="'+esc(pg.area)+'">'+
      '<header class="top"><div><h1>'+esc(pg.title)+' · '+esc(data.node.label)+'</h1>'+
      '<p class="onde">'+path+esc(data.node.label)+'<em>'+esc(data.periodText)+(data.report.inProgress?" (em andamento)":"")+'</em><em>'+esc(data.range?"Intervalo personalizado":f.read)+'</em></p>'+
      '<p class="meta">'+metaLine(page,data,f)+'</p>'+warn+'</div>'+
      '<div class="cls"><p>'+esc(page.badgeLabel)+' no período</p>'+badge(page)+scale(page)+'<small>'+esc(pg.rule)+'</small></div></header>'+
      '<div class="grid">'+cards+figs+'</div>'+bottom+
      '<footer><span>Eng Performance · Relatório executivo</span><span>'+esc(pg.note)+'</span><span>Números agregados do nó selecionado; o relatório não traz dados por pessoa.</span><span>'+(i+1)+' / '+data.report.pages.length+'</span></footer>'+
      '</section>';
  }
  function render(data){
    return data.report.pages.filter(p=>PAGE[p.key]).map((p,i)=>pageHtml(p,i,data)).join("");
  }

  /* ---------- montagem e impressão ----------
     A regra @page 16:9 entra no documento só enquanto o relatório está montado; fora disso vale o
     @page A4 do app.css, que é o do botão "PDF". */
  const ID="execReport",STYLE_ID="execReportPage";
  function unmount(){
    document.documentElement.classList.remove("rep-on");
    [ID,STYLE_ID].forEach(id=>{const el=document.getElementById(id);if(el)el.remove();});
  }
  function mount(data){
    unmount();
    const box=document.createElement("div");
    box.id=ID;box.className="rep";box.innerHTML=render(data);
    document.body.appendChild(box);
    const st=document.createElement("style");
    st.id=STYLE_ID;st.textContent="@page{size:1920px 1080px;margin:0}";
    document.head.appendChild(st);
    document.documentElement.classList.add("rep-on");
    return box;
  }
  function print(data){
    mount(data);
    const done=()=>{window.removeEventListener("afterprint",done);unmount();};
    window.addEventListener("afterprint",done);
    const go=()=>window.print();
    // As fontes já estão carregadas pelo app; esperar por elas custa nada e evita PDF sem a fonte.
    if(document.fonts&&document.fonts.ready)document.fonts.ready.then(go,go);else go();
  }
  window.EPReport={render,mount,unmount,print};
})();
