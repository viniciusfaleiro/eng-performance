/* Admin — Estrutura, Pessoas, Usuários, Histórico e os diálogos de remoção.

   Este arquivo desenha e pergunta; quem decide é o servidor. Toda ação destrutiva abre um diálogo
   "O que acontece" cujos números vêm de /api/admin/impact/** (contados nos eventos reais, com a
   mesma atribuição dos painéis), e toda mudança volta com o seu registro de auditoria — é dele que
   sai o "Desfazer" do aviso. Nada aqui apaga evento: remover do time encerra um vínculo numa data,
   desativar e arquivar marcam uma data, e só cadastro sem histórico é excluído de fato.

   Entrada (montada pelo index.html a cada carga): EPAdmin.setData({verticals, teams, people,
   users, repos, identities, me}) com as listas cruas de /api/admin/**. */
(function(){
  "use strict";
  const esc=(s)=>String(s==null?"":s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
  const $=(id)=>document.getElementById(id);
  const enc=encodeURIComponent;
  const pad=(x)=>String(x).padStart(2,"0");
  const isoOf=(d)=>d.getFullYear()+"-"+pad(d.getMonth()+1)+"-"+pad(d.getDate());
  const today=()=>isoOf(new Date());
  const addDays=(iso,k)=>{const p=iso.split("-").map(Number);const d=new Date(p[0],p[1]-1,p[2]);d.setDate(d.getDate()+k);return isoOf(d);};
  const br=(iso)=>{if(!iso)return "";const p=String(iso).slice(0,10).split("-");return p[2]+"/"+p[1]+"/"+p[0];};
  const num=(x)=>Number(x||0).toLocaleString("pt-BR");
  const np=(k,one,many)=>num(k)+" "+(k===1?one:many);
  const ROLE={admin:"Admin",exec:"Exec",manager:"Gestor",contributor:"Colaborador"};
  const STATUS={active:"Ativo",invited:"Convidado",disabled:"Desativado"};
  const STATUS_TAG={active:"ok",invited:"conv",disabled:"off"};
  const ACTION={
    "person.create":"Pessoa adicionada","person.leave-team":"Pessoa removida do time","person.move":"Pessoa movida",
    "person.join-team":"Pessoa colocada em um time","person.deactivate":"Pessoa desativada","person.reactivate":"Pessoa reativada",
    "person.delete":"Pessoa excluída","team.create":"Time criado","team.rename":"Time renomeado","team.manager":"Gestor do time alterado",
    "team.archive":"Time arquivado","team.restore":"Time restaurado","vertical.create":"Vertical criada","vertical.rename":"Vertical renomeada",
    "vertical.manager":"Gestor da vertical alterado","vertical.archive":"Vertical arquivada","vertical.restore":"Vertical restaurada",
    "account.create":"Conta criada","account.update":"Conta atualizada","account.disable":"Conta desativada","account.enable":"Conta reativada",
    "account.delete":"Conta excluída","account.password":"Senha redefinida","repository.register":"Repositório cadastrado",
    "repository.map":"Repositório vinculado a time","repository.remove":"Repositório removido","undo":"Desfeito"};
  const IRREVERSIBLE={"person.delete":1,"account.delete":1};
  const IC={
    fica:'<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M3.5 8.5 6.5 11.5 12.5 4.5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    muda:'<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M3 8h9M8.5 4.5 12 8l-3.5 3.5" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    perde:'<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M4 4l8 8M12 4l-8 8" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"/></svg>',
    volta:'<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><path d="M5.5 3 2.5 6l3 3M2.5 6h7a4 4 0 0 1 0 8H7" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    trava:'<svg width="16" height="16" viewBox="0 0 16 16" aria-hidden="true"><rect x="3.5" y="7" width="9" height="6.5" rx="1.5" fill="none" stroke="currentColor" stroke-width="1.6"/><path d="M5.5 7V5a2.5 2.5 0 0 1 5 0v2" fill="none" stroke="currentColor" stroke-width="1.6"/></svg>',
    cv:'<svg class="cv" width="12" height="12" viewBox="0 0 12 12" aria-hidden="true"><path d="M4.5 2.5 8 6 4.5 9.5" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>',
    mais:'<svg width="14" height="14" viewBox="0 0 14 14" aria-hidden="true"><circle cx="3" cy="7" r="1.2" fill="currentColor"/><circle cx="7" cy="7" r="1.2" fill="currentColor"/><circle cx="11" cy="7" r="1.2" fill="currentColor"/></svg>',
    x:'<svg width="12" height="12" viewBox="0 0 12 12" aria-hidden="true"><path d="M2.5 2.5l7 7M9.5 2.5l-7 7" stroke="currentColor" stroke-width="1.5" stroke-linecap="round"/></svg>'};

  let deps=null;
  let D={verticals:[],teams:[],people:[],users:[],repos:[],identities:[],me:null};
  const S={open:null,arq:false,q:"",pf:"ativas",drawer:null,audit:null,auditLoading:false};

  /* ---------- consultas sobre os dados carregados ---------- */
  const T=(id)=>D.teams.find(t=>t.id===id);
  const V=(id)=>D.verticals.find(v=>v.id===id);
  const P=(id)=>D.people.find(p=>p.id===id);
  const U=(id)=>D.users.find(u=>u.id===id);
  const cur=(p)=>(p.memberships||[]).find(m=>!m.end)||null;
  const lastStay=(p)=>(p.memberships||[]).slice().sort((a,b)=>a.start<b.start?1:-1)[0]||null;
  const isOff=(p)=>!!p.deactivatedOn;
  const members=(tid)=>D.people.filter(p=>!isOff(p)&&cur(p)&&cur(p).teamId===tid);
  const manages=(pid)=>D.teams.filter(t=>t.managerId===pid&&!t.archivedOn).map(t=>({level:"team",id:t.id,name:t.name}))
    .concat(D.verticals.filter(v=>v.managerId===pid&&!v.archivedOn).map(v=>({level:"vertical",id:v.id,name:v.name})));
  const acct=(pid)=>D.users.find(u=>u.personId===pid)||null;
  const idsOf=(pid)=>D.identities.filter(i=>i.personId===pid);
  const activeTeams=()=>D.teams.filter(t=>!t.archivedOn&&V(t.verticalId)&&!V(t.verticalId).archivedOn);
  const tname=(id)=>{const t=T(id);return t?t.name:id;};
  const vname=(id)=>{const v=V(id);return v?v.name:id;};
  const pname=(id)=>{if(!id)return "sem gestor";const p=P(id);return p?p.name:id;};
  const isMe=(u)=>!!(D.me&&(u.id===D.me.accountId||u.email===D.me.email));
  const activeAdmins=()=>D.users.filter(u=>u.role==="admin"&&u.status==="active");

  /* ---------- mensagens do servidor em português ---------- */
  const MSG=[
    [/must not be in the future/i,"A data não pode ser futura."],
    [/before the membership start/i,"A data é anterior à entrada da pessoa no time."],
    [/after the current membership start/i,"A data precisa ser posterior ao início do vínculo atual."],
    [/after the previous membership end/i,"A data precisa ser posterior ao fim do vínculo anterior."],
    [/last active administrator/i,"Esta é a única conta de administrador ativa."],
    [/own administrator access/i,"Você não pode remover o próprio acesso de administrador."],
    [/attributed history/i,"Esta pessoa tem histórico atribuído: desative em vez de excluir."],
    [/still has active teams/i,"A vertical ainda tem times ativos."],
    [/is archived/i,"O destino escolhido está arquivado."],
    [/already on this team/i,"A pessoa já está nesse time."],
    [/another active person/i,"O gestor precisa ser outra pessoa ativa."],
    [/manager is deactivated/i,"O gestor escolhido está desativado."],
    [/no longer be undone/i,"Não dá mais para desfazer esta mudança."],
    [/restore the vertical first/i,"Restaure a vertical primeiro."],
    [/not on a team/i,"A pessoa não está em um time."],
    [/already (archived|deactivated)/i,"Isso já foi feito por outra sessão; recarregue a tela."],
    [/name must not be blank|must not be blank/i,"Informe o nome."],
    [/not found/i,"Registro não encontrado; recarregue a tela."]];
  const pt=(e)=>{const m=(e&&e.message)||String(e);for(const r of MSG)if(r[0].test(m))return r[1];return "Não foi possível concluir: "+m;};

  /* ---------- aviso com desfazer ---------- */
  let toastTimer=null;
  function el(id,cls,extra){
    let n=$(id);
    if(!n){n=document.createElement("div");n.id=id;n.className=cls;if(extra)extra(n);document.body.appendChild(n);}
    return n;
  }
  function toast(msg,onUndo){
    const t=el("admToast","adm-toast",n=>{n.setAttribute("role","status");n.setAttribute("aria-live","polite");});
    t.innerHTML='<span>'+esc(msg)+'</span>'+(onUndo?'<button type="button">Desfazer</button>':'');
    t.classList.toggle("so",!onUndo);
    if(onUndo)t.querySelector("button").onclick=()=>{t.classList.remove("on");onUndo();};
    t.classList.add("on");clearTimeout(toastTimer);
    toastTimer=setTimeout(()=>t.classList.remove("on"),onUndo?10000:2800);
  }
  /* Depois de uma mudança: fecha o diálogo, recarrega tudo e oferece o desfazer. O desfazer é o do
     registro quando o servidor guardou o estado anterior; senão, a operação inversa. */
  function done(res,msg,inverse){
    closeDlg();S.audit=null;
    const undo=res&&res.undoable
      ?()=>deps.jpost("/api/admin/audit/"+enc(res.id)+"/undo",{}).then(after).then(()=>toast("Desfeito: "+msg)).catch(e=>toast(pt(e)))
      :inverse?()=>inverse().then(after).then(()=>toast("Desfeito: "+msg)).catch(e=>toast(pt(e))):null;
    return after().then(()=>toast(msg,undo));
  }
  function after(){S.audit=null;return deps.reload().then(()=>{if(S.drawer){if(P(S.drawer))openPerson(S.drawer);else closeDrawer();}});}

  /* ---------- diálogo ---------- */
  const cq=(items)=>'<ul class="cq">'+items.filter(Boolean).map(i=>'<li class="'+i[0]+'">'+IC[i[0]]+'<span>'+i[1]+(i[2]?'<small>'+i[2]+'</small>':'')+'</span></li>').join("")+'</ul>';
  const rev=(ok,html)=>'<div class="rev'+(ok?"":" nao")+'">'+(ok?IC.volta:IC.trava)+'<span>'+html+'</span></div>';
  const acoes=(label,cls,extra)=>'<div class="erro" id="admErr" role="alert" hidden></div><div class="acoes">'+(extra||"")+'<span class="esp"></span><button type="button" class="bt" data-ad="close">Cancelar</button><button type="button" class="bt '+cls+'" id="admOk">'+label+'</button></div>';
  const fechar=(label)=>'<div class="acoes"><span class="esp"></span><button type="button" class="bt pri" data-ad="close">'+(label||"Entendi")+'</button></div>';
  const opts=(list,sel,empty)=>(empty!=null?'<option value="">'+esc(empty)+'</option>':'')+list.map(o=>'<option value="'+esc(o[0])+'"'+(o[0]===sel?" selected":"")+'>'+esc(o[1])+'</option>').join("");
  const teamOpts=(sel,except,empty)=>opts(activeTeams().filter(t=>t.id!==except).map(t=>[t.id,vname(t.verticalId)+" › "+t.name]),sel,empty);
  const peopleOpts=(sel,except,empty)=>opts(D.people.filter(p=>!isOff(p)&&p.id!==except).map(p=>[p.id,p.name]),sel,empty);
  let lastFocus=null;
  function dlg(html){
    const d=el("admDlg","adm adm-dlg");
    if(!d.classList.contains("on"))lastFocus=document.activeElement;
    d.oninput=null; // o recálculo do diálogo anterior não pode sobreviver a este
    d.innerHTML='<div class="dc" role="dialog" aria-modal="true" aria-labelledby="admDlgT">'+html+'</div>';
    d.classList.add("on");
    const f=d.querySelector("input,select")||d.querySelector("button");if(f)f.focus();
  }
  function closeDlg(){const d=$("admDlg");if(!d||!d.classList.contains("on"))return;d.classList.remove("on");d.oninput=null;d.innerHTML="";if(lastFocus&&lastFocus.focus&&document.contains(lastFocus))lastFocus.focus();}
  function fail(e){const b=$("admOk");if(b){b.disabled=false;b.removeAttribute("aria-busy");}const x=$("admErr");if(x){x.textContent=pt(e);x.hidden=false;}else toast(pt(e));}
  function submit(fn){const b=$("admOk");b.onclick=()=>{b.disabled=true;b.setAttribute("aria-busy","true");const x=$("admErr");if(x)x.hidden=true;fn().catch(fail);};}
  const impact=(path)=>deps.jget("/api/admin/impact/"+path);
  const WAIT='<p class="cq wait">Contando nos eventos carregados…</p>';

  /* ---------- 1. remover do time / mover / colocar em um time ---------- */
  function dlgLeave(pid,mode){
    const p=P(pid),m=cur(p);if(!p||!m)return;
    const t=T(m.teamId)||{id:m.teamId,name:m.teamId,verticalId:null},a=acct(pid);
    const mgr=t.managerId===pid;
    dlg('<h2 id="admDlgT">'+(mode==="move"?"Mover "+esc(p.name)+" de time":"Remover "+esc(p.name)+" do time "+esc(t.name))+'</h2>'+
      '<p class="lead">O vínculo com '+esc(t.name)+' é encerrado numa data. Nada do que já foi medido é apagado nem muda de lugar.</p>'+
      '<div class="campos"><label class="f"><span id="admDateL"></span><input type="date" id="admDate" value="'+today()+'" max="'+today()+'"><small>No time desde '+br(m.start)+'</small></label>'+
      '<label class="f">Depois disso<select id="admNext">'+teamOpts(null,t.id,"Fica sem time")+'</select><small>Sem time, o trabalho novo não conta para nenhum time</small></label>'+
      (mgr?'<label class="f full">'+esc(p.name)+' é gestor(a) de '+esc(t.name)+'. Quem assume?<select id="admMgr"><option value="keep">Manter '+esc(p.name)+' como gestor(a)</option>'+peopleOpts(null,pid)+'<option value="none">Deixar o time sem gestor</option></select><small>Gestão é um papel à parte: sair do time não o remove sozinho</small></label>':'')+
      '</div><h3>O que acontece</h3><div id="admCq">'+WAIT+'</div>'+
      rev(true,"Dá para desfazer logo em seguida, pelo aviso na tela: o vínculo volta como estava. Nenhum evento é apagado.")+acoes("","pri"));
    if(mode==="move"&&$("admNext").options.length>1)$("admNext").selectedIndex=1;
    let imp=null,key="";
    const read=()=>{const next=$("admNext").value,d=$("admDate").value||today();return {next,d,lastDay:next?addDays(d,-1):d,mg:mgr?$("admMgr").value:"keep"};};
    const paint=()=>{
      const r=read(),nt=r.next?T(r.next):null;
      $("admDateL").textContent=nt?"Primeiro dia em "+nt.name:"Último dia em "+t.name;
      $("admDate").min=nt?addDays(m.start,1):m.start;
      $("admOk").textContent=nt?"Mover para "+nt.name:"Remover de "+t.name;
      if(!imp){$("admCq").innerHTML=WAIT;return;}
      $("admCq").innerHTML=cq([
        ["fica","<b>"+np(imp.eventsKept,"evento","eventos")+"</b> de "+br(m.start)+" a "+br(r.lastDay)+" "+(imp.eventsKept===1?"continua":"continuam")+" em "+esc(t.name)+".","Os períodos passados de "+esc(t.name)+(t.verticalId?" e de "+esc(vname(t.verticalId)):"")+" não mudam."],
        imp.eventsAfter>0?["muda","<b>"+np(imp.eventsAfter,"evento","eventos")+"</b> de "+br(addDays(r.lastDay,1))+" até hoje "+(imp.eventsAfter===1?"sai":"saem")+" de "+esc(t.name)+(nt?" e "+(imp.eventsAfter===1?"passa":"passam")+" a contar para "+esc(nt.name)+".":" e "+(imp.eventsAfter===1?"fica":"ficam")+" sem atribuição."),"A data é retroativa: os números desses dias são recalculados."]:null,
        nt?["muda","A partir de "+br(r.d)+", o que "+esc(p.name)+" fizer conta para <b>"+esc(nt.name)+"</b> ("+esc(vname(nt.verticalId))+")."]
          :["muda","A partir de "+br(addDays(r.lastDay,1))+", "+esc(p.name)+" fica <b>sem time</b>: o trabalho continua sendo guardado, mas não conta para nenhum time.","A cobertura de atribuição cai enquanto a pessoa não entrar em outro time."],
        mgr?(r.mg==="keep"?["fica",esc(p.name)+" continua gestor(a) de "+esc(t.name)+" e mantém a visão de coaching do time."]
          :["muda",(r.mg==="none"?esc(t.name)+" fica <b>sem gestor</b>: ninguém vê o painel individual dos liderados até um novo ser definido.":"<b>"+esc(pname(r.mg))+"</b> passa a ser gestor(a) de "+esc(t.name)+" e a ver o painel individual dos liderados."),esc(p.name)+" deixa de ver o painel individual das pessoas de "+esc(t.name)+"."]):null,
        a?["fica","A conta de acesso ("+esc(a.email)+") continua como está."+(nt?"":" Sem time, ela enxerga só o próprio painel.")]:null,
        ["fica","O painel individual de "+esc(p.name)+" continua existindo, com todo o histórico."]]);
    };
    const refresh=()=>{const r=read();paint();if(key===r.lastDay)return;key=r.lastDay;imp=null;paint();
      impact("people/"+enc(pid)+"?date="+r.lastDay).then(x=>{if(key===r.lastDay&&$("admCq")){imp=x;paint();}}).catch(fail);};
    $("admDlg").oninput=refresh;refresh();
    submit(()=>{const r=read(),body={changeManager:r.mg!=="keep",newManagerId:r.mg==="keep"||r.mg==="none"?null:r.mg};
      return (r.next
        ?deps.jpost("/api/admin/people/"+enc(pid)+"/team-change",Object.assign({teamId:r.next,effectiveDate:r.d},body))
        :deps.jpost("/api/admin/people/"+enc(pid)+"/leave-team",Object.assign({lastDay:r.d},body)))
        .then(res=>done(res,r.next?p.name+" movido(a) para "+tname(r.next):p.name+" removido(a) de "+t.name));});
  }
  function dlgJoin(pid){
    const p=P(pid);if(!p)return;const ls=lastStay(p),min=ls&&ls.end?addDays(ls.end,1):"";
    if(!activeTeams().length){toast("Não há time ativo para receber a pessoa");return;}
    dlg('<h2 id="admDlgT">Colocar '+esc(p.name)+' em um time</h2><p class="lead">Abre um novo vínculo a partir da data. O que foi feito no intervalo sem time continua sem atribuição, a menos que a data cubra esse intervalo.</p>'+
      '<div class="campos"><label class="f">Time<select id="admNext">'+teamOpts(null)+'</select></label><label class="f">Primeiro dia<input type="date" id="admDate" value="'+today()+'" max="'+today()+'"'+(min?' min="'+min+'"':'')+'>'+(ls&&ls.end?'<small>Último vínculo terminou em '+br(ls.end)+'</small>':'')+'</label></div>'+
      rev(true,"Dá para desfazer logo em seguida, pelo aviso na tela.")+acoes("Colocar no time","pri"));
    submit(()=>{const tid=$("admNext").value;return deps.jpost("/api/admin/people/"+enc(pid)+"/team-change",{teamId:tid,effectiveDate:$("admDate").value||today()})
      .then(res=>done(res,p.name+" entrou em "+tname(tid)));});
  }

  /* ---------- 2. desativar / reativar / excluir pessoa ---------- */
  function dlgDeactivate(pid){
    const p=P(pid);if(!p)return;const m=cur(p),t=m?T(m.teamId):null,man=manages(pid),a=acct(pid),ids=idsOf(pid);
    const canDisable=a&&a.status!=="disabled";
    dlg('<h2 id="admDlgT">Desativar '+esc(p.name)+'</h2><p class="lead">Para quem saiu da empresa ou da engenharia. A pessoa sai das listas e da navegação daqui para frente; o passado fica exatamente como está.</p>'+
      '<div class="campos"><label class="f">Último dia'+(t?' em '+esc(t.name):'')+'<input type="date" id="admDate" value="'+today()+'" max="'+today()+'"'+(m?' min="'+m.start+'"':'')+'></label>'+
      (canDisable?'<label class="f">Conta de acesso<select id="admAcc"><option value="1">Desativar também ('+esc(a.email)+')</option><option value="0">Manter ativa</option></select></label>':'<span></span>')+
      man.map((x,i)=>'<label class="f full">Gestor(a) '+(x.level==="team"?"do time ":"da vertical ")+esc(x.name)+'. Quem assume?<select data-mg="'+i+'">'+peopleOpts(null,pid,"Deixar sem gestor")+'</select></label>').join("")+'</div>'+
      '<h3>O que acontece</h3><div id="admCq">'+WAIT+'</div>'+
      rev(true,"Dá para desfazer logo em seguida, pelo aviso na tela. Depois disso, <b>Reativar</b> devolve a pessoa às listas, e você escolhe o time de novo.")+acoes("Desativar pessoa","perigo"));
    let imp=null,key="";
    const paint=()=>{
      const d=$("admDate").value||today();
      if(!imp){$("admCq").innerHTML=WAIT;return;}
      const stays=(p.memberships||[]).length;
      $("admCq").innerHTML=cq([
        ["fica","<b>"+np(imp.eventsTotal-imp.eventsAfter,"evento","eventos")+"</b> "+(imp.eventsTotal-imp.eventsAfter===1?"continua atribuído":"continuam atribuídos")+(stays>1?" aos "+stays+" times por onde passou":t?" a "+esc(t.name):"")+". Nenhum período passado muda.",
          ids.length?np(ids.length,"identidade de commit continua vinculada","identidades de commit continuam vinculadas")+": é esse vínculo que mantém o histórico atribuído.":null],
        imp.eventsAfter>0?["muda","<b>"+np(imp.eventsAfter,"evento","eventos")+"</b> de "+br(addDays(d,1))+" até hoje "+(imp.eventsAfter===1?"fica":"ficam")+" sem atribuição.","A data é retroativa: os números desses dias são recalculados."]:null,
        t?["muda","O vínculo com "+esc(t.name)+" termina em "+br(d)+". Depois disso, o que essas identidades produzirem fica <b>sem atribuição</b>."]:null,
        ["muda",esc(p.name)+" sai da navegação, do heatmap e das listas de seleção."],
        man.length?["muda","Deixa de ser gestor(a) de "+man.map(x=>esc(x.name)).join(" e ")+" e perde a visão de coaching.","Sem substituto, os liderados ficam sem ninguém que veja o painel individual deles."]:null,
        canDisable?["muda",($("admAcc").value==="1"?"A conta "+esc(a.email)+" é <b>desativada</b>: não entra mais na plataforma.":"A conta "+esc(a.email)+" continua ativa e passa a ver só o próprio painel.")]:null,
        ["fica","O painel individual é mantido, com o histórico até "+br(d)+"."]]);
    };
    const refresh=()=>{const d=$("admDate").value||today();paint();if(key===d)return;key=d;imp=null;paint();
      impact("people/"+enc(pid)+"?date="+d).then(x=>{if(key===d&&$("admCq")){imp=x;paint();}}).catch(fail);};
    $("admDlg").oninput=refresh;refresh();
    submit(()=>{const repl={};$("admDlg").querySelectorAll("[data-mg]").forEach(s=>{repl[man[+s.dataset.mg].id]=s.value||null;});
      return deps.jpost("/api/admin/people/"+enc(pid)+"/deactivate",{lastDay:$("admDate").value||today(),disableAccount:canDisable?$("admAcc").value==="1":false,managerReplacements:repl})
        .then(res=>done(res,p.name+" desativado(a)"));});
  }
  function dlgReactivate(pid){
    const p=P(pid);if(!p)return;const a=acct(pid),ls=lastStay(p),min=ls&&ls.end?addDays(ls.end,1):"";
    dlg('<h2 id="admDlgT">Reativar '+esc(p.name)+'</h2><p class="lead">A pessoa volta às listas. O intervalo em que ficou desativada continua sem atribuição.</p>'+
      '<div class="campos"><label class="f">Time<select id="admNext">'+teamOpts(null,null,"Sem time por enquanto")+'</select></label><label class="f">Primeiro dia no time<input type="date" id="admDate" value="'+today()+'" max="'+today()+'"'+(min?' min="'+min+'"':'')+'></label></div>'+
      (a&&a.status==="disabled"?cq([["fica","A conta de acesso ("+esc(a.email)+") continua desativada. Reative-a em Usuários, se for o caso."]]):'')+
      rev(true,"Dá para desfazer logo em seguida, pelo aviso na tela.")+acoes("Reativar","pri"));
    const sync=()=>{$("admDate").disabled=!$("admNext").value;};
    $("admNext").onchange=sync;sync();
    submit(()=>{const tid=$("admNext").value;return deps.jpost("/api/admin/people/"+enc(pid)+"/reactivate",{teamId:tid||null,effectiveDate:tid?($("admDate").value||today()):null})
      .then(res=>done(res,p.name+" reativado(a)"));});
  }
  function dlgDeletePerson(pid){
    const p=P(pid);if(!p)return;
    dlg('<h2 id="admDlgT">Excluir o cadastro de '+esc(p.name)+'</h2>'+WAIT+fechar("Cancelar"));
    impact("people/"+enc(pid)).then(imp=>{
      if(!$("admDlgT"))return;
      const a=acct(pid),man=manages(pid),stays=(p.memberships||[]).length;
      if(!imp.deletable){
        dlg('<h2 id="admDlgT">'+esc(p.name)+' não pode ser excluído(a)</h2><p class="lead">Excluir apaga o cadastro e os vínculos de time. Com histórico, isso mudaria números que já foram lidos.</p>'+
          cq([imp.eventsTotal>0?["perde","<b>"+np(imp.eventsTotal,"evento atribuído deixaria","eventos atribuídos deixariam")+"</b> de pertencer a qualquer time, e os períodos passados mudariam."]:null,
              ["perde",np(imp.identities.length,"identidade de commit ficaria","identidades de commit ficariam")+" sem pessoa."]])+
          '<div class="bloq">Use <b>Desativar</b>: tira a pessoa do dia a dia e mantém o histórico como está.</div>'+
          '<div class="acoes"><span class="esp"></span><button type="button" class="bt" data-ad="close">Fechar</button>'+(isOff(p)?'':'<button type="button" class="bt perigo" id="admOk">Desativar em vez de excluir</button>')+'</div>');
        if($("admOk"))$("admOk").onclick=()=>dlgDeactivate(pid);return;
      }
      dlg('<h2 id="admDlgT">Excluir o cadastro de '+esc(p.name)+'</h2><p class="lead">Para cadastro criado por engano. Só é possível porque nenhuma identidade de commit, e portanto nenhum evento, está ligado a esta pessoa.</p>'+
        cq([["perde","O cadastro e "+np(stays,"vínculo de time é apagado","vínculos de time são apagados")+"."],
            a?["muda","A conta "+esc(a.email)+" continua existindo, sem pessoa vinculada."]:null,
            man.length?["muda",man.map(x=>esc(x.name)).join(", ")+(man.length>1?" ficam":" fica")+" sem gestor."]:null,
            ["fica","Nenhuma métrica muda: 0 eventos atribuídos."]])+
        rev(false,"<b>Não dá para desfazer.</b> Para recuperar, será preciso cadastrar a pessoa de novo.")+
        '<div class="campos"><label class="f full">Digite o nome da pessoa para confirmar<input id="admType" autocomplete="off" placeholder="'+esc(p.name)+'"></label></div>'+acoes("Excluir definitivamente","perigo cheio"));
      $("admOk").disabled=true;$("admType").oninput=()=>{$("admOk").disabled=$("admType").value.trim()!==p.name;};
      submit(()=>deps.jdel("/api/admin/people/"+enc(pid)).then(res=>{if(S.drawer===pid)closeDrawer();return done(res,"Cadastro de "+p.name+" excluído");}));
    }).catch(fail);
  }

  /* ---------- 3. times e verticais ---------- */
  function dlgArchiveTeam(tid){
    const t=T(tid);if(!t)return;const ms=members(tid),rs=D.repos.filter(r=>r.teamId===tid),others=activeTeams().filter(x=>x.id!==tid);
    const minDate=ms.reduce((mx,p)=>cur(p).start>mx?cur(p).start:mx,"");
    dlg('<h2 id="admDlgT">Arquivar o time '+esc(t.name)+'</h2><p class="lead">O time deixa de existir daqui para frente e continua nos períodos em que existiu. Arquivar não apaga nada.</p>'+
      '<div class="campos"><label class="f full">Último dia do time<input type="date" id="admDate" value="'+today()+'" max="'+today()+'"'+(minDate?' min="'+minDate+'"':'')+'></label></div>'+
      (ms.length?'<h3>'+np(ms.length,"pessoa no time","pessoas no time")+': '+ms.map(p=>esc(p.name)).join(", ")+'</h3><div class="opc">'+
        (others.length?'<label><input type="radio" name="admPm" value="move" checked><span>Mover para outro time<small>Cada vínculo com '+esc(t.name)+' é encerrado e um novo é aberto no dia seguinte.</small><select id="admTo">'+teamOpts(null,tid)+'</select></span></label>':'')+
        '<label><input type="radio" name="admPm" value="none"'+(others.length?'':' checked')+'><span>Deixar sem time<small>O trabalho novo delas fica sem atribuição até você colocá-las em um time.</small></span></label></div>':'')+
      (rs.length?'<h3>'+np(rs.length,"repositório","repositórios")+': '+rs.map(r=>esc(r.key)).join(", ")+'</h3><div class="opc">'+
        '<label><input type="radio" name="admRm" value="keep" checked><span>Manter no time arquivado<small>O histórico DORA fica onde está. Deploys novos desses repositórios continuam contando para o time arquivado, fora da navegação.</small></span></label>'+
        (others.length?'<label><input type="radio" name="admRm" value="move"><span>Passar para outro time<small>O vínculo repositório → time não tem data: <b>todo o histórico DORA</b> desses repositórios passa a contar para o novo time.</small><select id="admRepoTo">'+teamOpts(null,tid)+'</select></span></label>':'')+'</div>':'')+
      '<h3>O que acontece</h3><div id="admCq">'+WAIT+'</div>'+
      rev(true,"Dá para desfazer logo em seguida, pelo aviso na tela: pessoas e repositórios voltam junto. Depois disso, <b>Restaurar</b> devolve só o time à navegação.")+acoes("Arquivar time","perigo"));
    let imp=null,key="";
    const pick=(n)=>{const r=document.querySelector('#admDlg [name='+n+']:checked');return r?r.value:null;};
    const paint=()=>{
      const d=$("admDate").value||today(),pm=pick("admPm"),rm=pick("admRm");
      if(!imp){$("admCq").innerHTML=WAIT;return;}
      $("admCq").innerHTML=cq([
        ["fica","<b>"+np(imp.eventsKept,"evento","eventos")+"</b> do histórico de "+esc(t.name)+" "+(imp.eventsKept===1?"continua":"continuam")+" contando para o time e para "+esc(vname(t.verticalId))+" nos períodos até "+br(d)+"."],
        ["muda",esc(t.name)+" sai da navegação e das listas. Nos painéis e no heatmap, continua aparecendo nos períodos que começam até "+br(d)+"."],
        ms.length?["muda",pm==="move"?np(ms.length,"pessoa passa","pessoas passam")+" a contar para <b>"+esc(tname($("admTo").value))+"</b> a partir de "+br(addDays(d,1))+".":np(ms.length,"pessoa fica","pessoas ficam")+" <b>sem time</b>; a cobertura de atribuição cai."]:null,
        rs.length&&rm==="move"?["muda","O histórico DORA de "+np(rs.length,"repositório","repositórios")+" muda de dono: sai de "+esc(t.name)+" em <b>todos os períodos</b>."]:null,
        t.managerId?["muda",esc(pname(t.managerId))+" deixa de ver o time e o painel individual dessas pessoas como gestor(a) de "+esc(t.name)+"."]:null]);
    };
    const refresh=()=>{const d=$("admDate").value||today();paint();if(key===d)return;key=d;imp=null;paint();
      impact("teams/"+enc(tid)+"?date="+d).then(x=>{if(key===d&&$("admCq")){imp=x;paint();}}).catch(fail);};
    $("admDlg").oninput=refresh;refresh();
    submit(()=>deps.jpost("/api/admin/teams/"+enc(tid)+"/archive",{lastDay:$("admDate").value||today(),
        movePeopleToTeamId:pick("admPm")==="move"?$("admTo").value:null,moveRepositoriesToTeamId:pick("admRm")==="move"?$("admRepoTo").value:null})
      .then(res=>done(res,"Time "+t.name+" arquivado")));
  }
  function dlgArchiveVertical(vid){
    const v=V(vid);if(!v)return;const ts=D.teams.filter(t=>t.verticalId===vid&&!t.archivedOn);
    if(ts.length){
      dlg('<h2 id="admDlgT">'+esc(v.name)+' ainda tem '+np(ts.length,"time ativo","times ativos")+'</h2><p class="lead">Uma vertical só é arquivada vazia. Arquive cada time antes.</p>'+
        '<div class="bloq">'+ts.map(t=>'<b>'+esc(t.name)+'</b> · '+np(members(t.id).length,"pessoa","pessoas")).join("<br>")+'</div>'+
        cq([["fica","Mudar um time de vertical não é oferecido: o vínculo time → vertical não tem data, e o histórico inteiro iria junto.","Se o trabalho continua em outra vertical, arquive o time e crie um novo lá."]])+fechar());
      return;
    }
    dlg('<h2 id="admDlgT">Arquivar a vertical '+esc(v.name)+'</h2><p class="lead">Sem times ativos. A vertical sai da navegação e continua nos períodos em que teve times.</p>'+
      cq([["fica","O histórico dos times arquivados de "+esc(v.name)+" continua somando na vertical nos períodos passados."],
          v.managerId?["muda",esc(pname(v.managerId))+" deixa de ver a vertical como gestor(a)."]:null])+
      rev(true,"Dá para desfazer: <b>Restaurar</b> devolve a vertical à navegação.")+acoes("Arquivar vertical","perigo"));
    submit(()=>deps.jpost("/api/admin/verticals/"+enc(vid)+"/archive",{lastDay:today()}).then(res=>done(res,"Vertical "+v.name+" arquivada")));
  }
  function restore(kind,id){
    const o=kind==="t"?T(id):V(id);if(!o)return;
    deps.jpost("/api/admin/"+(kind==="t"?"teams/":"verticals/")+enc(id)+"/restore",{})
      .then(res=>done(res,(kind==="t"?"Time ":"Vertical ")+o.name+(kind==="t"?" restaurado":" restaurada"))).catch(e=>toast(pt(e)));
  }
  function dlgRename(kind,id){
    const o=kind==="t"?T(id):V(id);if(!o)return;
    dlg('<h2 id="admDlgT">Renomear '+(kind==="t"?"o time":"a vertical")+'</h2><p class="lead">O nome novo vale para todos os períodos, inclusive os passados; o nome antigo não é guardado. O histórico não muda.</p>'+
      '<div class="campos"><label class="f full">Nome<input id="admName" value="'+esc(o.name)+'" maxlength="200"></label></div>'+acoes("Salvar nome","pri"));
    submit(()=>{const nv=$("admName").value.trim();if(!nv)return Promise.reject(new Error("name must not be blank"));
      if(nv===o.name){closeDlg();return Promise.resolve();}
      return deps.jput("/api/admin/"+(kind==="t"?"teams/":"verticals/")+enc(id),{name:nv}).then(res=>done(res,"Renomeado para "+nv));});
  }
  function dlgManager(kind,id){
    const o=kind==="t"?T(id):V(id);if(!o)return;const url="/api/admin/"+(kind==="t"?"teams/":"verticals/")+enc(id)+"/manager",old=o.managerId||null;
    dlg('<h2 id="admDlgT">Gestor '+(kind==="t"?"do time ":"da vertical ")+esc(o.name)+'</h2><p class="lead">'+(kind==="t"?"O gestor do time vê o time e o painel individual dos próprios liderados.":"O gestor da vertical vê a vertical e os times dela, agregados.")+' Hoje: <b>'+esc(pname(old))+'</b>.</p>'+
      '<div class="campos"><label class="f full">Novo gestor<select id="admMgr">'+peopleOpts(old,null,"Sem gestor")+'</select></label></div>'+
      cq([["muda","A visão de gestor passa para a pessoa escolhida assim que você salvar; quem era gestor a perde."]])+
      rev(true,"Dá para desfazer logo em seguida, pelo aviso na tela.")+acoes("Salvar gestor","pri"));
    submit(()=>{const mg=$("admMgr").value||null;if(mg===old){closeDlg();return Promise.resolve();}
      return deps.jput(url,{managerId:mg}).then(()=>done(null,"Gestor de "+o.name+": "+pname(mg),()=>deps.jput(url,{managerId:old})));});
  }

  /* ---------- 4. contas ---------- */
  function guard(u){
    if(isMe(u))return "Esta é a conta com que você está logado. Peça a outro administrador.";
    if(u.role==="admin"&&u.status==="active"&&activeAdmins().length<=1)return "É a única conta de administrador ativa. Promova outra conta a Admin antes.";
    return null;
  }
  const putUser=(u,status)=>deps.jput("/api/admin/users/"+enc(u.id),{name:u.name,role:u.role,status:status,personId:u.personId||null});
  function dlgAccountOff(uid){
    const u=U(uid);if(!u)return;const g=guard(u),p=u.personId?P(u.personId):null;
    if(g){dlg('<h2 id="admDlgT">Não é possível desativar '+esc(u.name)+'</h2><div class="bloq">'+esc(g)+'</div>'+fechar());return;}
    dlg('<h2 id="admDlgT">Desativar a conta de '+esc(u.name)+'</h2><p class="lead">Bloqueia o acesso à plataforma. A conta e o perfil ficam guardados.</p>'+
      cq([["muda",esc(u.email)+" não consegue mais entrar nem redefinir a senha."],
          ["fica","Perfil ("+esc(ROLE[u.role]||u.role)+"), pessoa vinculada e último acesso ficam registrados."],
          p?["fica","A pessoa <b>"+esc(p.name)+"</b> e todas as métricas dela não mudam: conta é acesso, não medida de trabalho.",manages(p.id).length?"Ela continua gestora no cadastro; só não consegue entrar para ver.":null]:["fica","Nenhuma métrica muda."]])+
      rev(true,"Dá para desfazer: <b>Reativar conta</b> devolve o acesso com a mesma senha.")+acoes("Desativar conta","perigo"));
    const before=u.status;
    submit(()=>putUser(u,"disabled").then(()=>done(null,"Conta de "+u.name+" desativada",()=>putUser(u,before))));
  }
  function accountOn(uid){
    const u=U(uid);if(!u)return;
    putUser(u,"active").then(()=>done(null,"Conta de "+u.name+" reativada",()=>putUser(u,"disabled"))).catch(e=>toast(pt(e)));
  }
  function dlgAccountDel(uid){
    const u=U(uid);if(!u)return;const g=guard(u),p=u.personId?P(u.personId):null;
    if(g){dlg('<h2 id="admDlgT">Não é possível excluir '+esc(u.name)+'</h2><div class="bloq">'+esc(g)+'</div>'+fechar());return;}
    dlg('<h2 id="admDlgT">Excluir a conta de '+esc(u.name)+'</h2><p class="lead">Apaga o login. Se a intenção é só impedir o acesso, desativar resolve e pode ser desfeito.</p>'+
      cq([["perde","Login, senha, perfil ("+esc(ROLE[u.role]||u.role)+") e o registro de último acesso de "+esc(u.email)+"."],
          p?["fica","A pessoa <b>"+esc(p.name)+"</b>, o time, o histórico e as identidades de commit já vinculadas continuam como estão."]:["fica","Nenhuma pessoa está vinculada a esta conta; nenhuma métrica muda."],
          p&&manages(p.id).length?["muda",esc(p.name)+" continua gestor(a) no cadastro, mas ninguém acessa essa visão até existir outra conta vinculada."]:null,
          ["muda","Identidades de commit novas com este e-mail deixam de ser associadas automaticamente a uma pessoa."]])+
      rev(false,"<b>Não dá para desfazer.</b> Uma conta nova com o mesmo e-mail começa do zero, com outra senha.")+
      '<div class="campos"><label class="f full">Digite o e-mail da conta para confirmar<input id="admType" autocomplete="off" placeholder="'+esc(u.email)+'"></label></div>'+
      acoes("Excluir conta","perigo cheio",u.status!=="disabled"?'<button type="button" class="bt" id="admAlt">Só desativar</button>':''));
    $("admOk").disabled=true;$("admType").oninput=()=>{$("admOk").disabled=$("admType").value.trim().toLowerCase()!==u.email.toLowerCase();};
    if($("admAlt"))$("admAlt").onclick=()=>dlgAccountOff(uid);
    submit(()=>deps.jdel("/api/admin/users/"+enc(uid)).then(()=>done(null,"Conta "+u.email+" excluída")));
  }

  /* ---------- 5. repositório ---------- */
  function confirmRepo(key){
    const r=D.repos.find(x=>x.key===key);if(!r)return;
    dlg('<h2 id="admDlgT">Remover o repositório '+esc(r.key)+'</h2><p class="lead">Tira o repositório do cadastro. Os eventos já carregados ficam na base.</p><div id="admCq">'+WAIT+'</div>'+
      rev(true,"Dá para desfazer: o aviso na tela recadastra com o mesmo time, e a atribuição volta inteira.")+acoes("Remover repositório","perigo"));
    impact("repositories/"+enc(key)).then(imp=>{if(!$("admCq"))return;
      $("admCq").innerHTML=cq([
        ["fica","<b>"+np(imp.events,"evento","eventos")+"</b> (commits, PRs, deploys) "+(imp.events===1?"continua guardado":"continuam guardados")+"."],
        imp.teamId?["muda",(imp.deploys>0?"<b>"+np(imp.deploys,"deploy","deploys")+"</b> deste repositório "+(imp.deploys===1?"sai":"saem"):"Os deploys deste repositório saem")+" da DORA de "+esc(imp.teamName||imp.teamId)+" em <b>todos os períodos</b>, porque deixam de ter um time."]:["fica","Já está sem time: nada muda na DORA."],
        ["muda","A sincronização para de buscar este repositório."]]);}).catch(fail);
    submit(()=>deps.jdel("/api/admin/repositories/"+enc(key)).then(()=>done(null,"Repositório "+r.key+" removido",
      ()=>deps.jpost("/api/admin/repositories",{key:r.key,organization:r.organization,project:r.project,teamId:r.teamId||null,productionStage:r.productionStage||null}))));
  }

  /* ---------- menus ---------- */
  function closePop(){const p=$("admPop");if(p)p.remove();document.querySelectorAll('.adm .mais[aria-expanded="true"]').forEach(b=>b.setAttribute("aria-expanded","false"));}
  function pop(btn,items){
    closePop();
    const r=btn.getBoundingClientRect(),m=document.createElement("div");m.className="adm-pop";m.id="admPop";m.setAttribute("role","menu");
    m.innerHTML=items.filter(Boolean).map(i=>i==="-"?"<hr>":'<button type="button" role="menuitem" data-ad="'+esc(i[0])+'"'+(i[2]?' class="per"':'')+'>'+esc(i[1])+(i[3]?'<small>'+esc(i[3])+'</small>':'')+'</button>').join("");
    document.body.appendChild(m);btn.setAttribute("aria-expanded","true");
    const w=m.offsetWidth,h=m.offsetHeight;let x=Math.min(r.right-w,window.innerWidth-w-8),y=r.bottom+6;if(y+h>window.innerHeight-8)y=Math.max(8,r.top-h-6);
    m.style.left=(Math.max(8,x)+window.scrollX)+"px";m.style.top=(y+window.scrollY)+"px";
    m.querySelector("button").focus();m._from=btn;
  }
  function menuFor(a){
    const i=a.indexOf("|"),k=a.slice(0,i),id=a.slice(i+1);
    if(k==="mv")return [["renv|"+id,"Renomear"],["mgv|"+id,"Trocar gestor"],["newt|"+id,"Novo time nesta vertical"],"-",["arqv|"+id,"Arquivar vertical",1,"Sai da navegação; o histórico fica"]];
    if(k==="mt")return [["rent|"+id,"Renomear"],["mgt|"+id,"Trocar gestor"],["newp|"+id,"Adicionar pessoa"],"-",["arqt|"+id,"Arquivar time",1,"Sai da navegação; o histórico fica"]];
    if(k==="mp"){const p=P(id);if(!p)return [];const on=cur(p);
      return [["person|"+id,"Ver vínculos e histórico"],
        isOff(p)?null:(on?["move|"+id,"Mover para outro time"]:["join|"+id,"Colocar em um time"]),
        !isOff(p)&&on?["leave|"+id,"Remover do time"]:null,"-",
        isOff(p)?["on|"+id,"Reativar"]:["off|"+id,"Desativar pessoa",1,"Saiu da empresa ou da engenharia"],
        ["delp|"+id,"Excluir cadastro",1,"Só para cadastro sem histórico"]];}
    if(k==="mu"){const u=U(id);if(!u)return [];
      return [["edu|"+id,"Editar"],["pwd|"+id,"Redefinir senha"],"-",
        u.status==="disabled"?["accon|"+id,"Reativar conta"]:["accoff|"+id,"Desativar conta",1,"Bloqueia o acesso; pode ser desfeito"],
        ["accdel|"+id,"Excluir conta",1,"Apaga o login; não pode ser desfeito"]];}
    return [];
  }
  function run(a){
    const i=a.indexOf("|"),k=i<0?a:a.slice(0,i),id=i<0?"":a.slice(i+1);
    const f={close:closeDlg,dw:closeDrawer,
      leave:()=>dlgLeave(id),move:()=>dlgLeave(id,"move"),join:()=>dlgJoin(id),off:()=>dlgDeactivate(id),on:()=>dlgReactivate(id),
      delp:()=>dlgDeletePerson(id),person:()=>openPerson(id),
      arqt:()=>dlgArchiveTeam(id),arqv:()=>dlgArchiveVertical(id),rent:()=>dlgRename("t",id),renv:()=>dlgRename("v",id),
      mgt:()=>dlgManager("t",id),mgv:()=>dlgManager("v",id),rest:()=>restore("t",id),resv:()=>restore("v",id),
      newv:()=>deps.verticalModal(),newt:()=>deps.teamModal(id||null),newp:()=>deps.personModal(id||null),
      newu:()=>deps.userModal(null),edu:()=>deps.userModal(id),pwd:()=>deps.passwordModal(id),
      accoff:()=>dlgAccountOff(id),accon:()=>accountOn(id),accdel:()=>dlgAccountDel(id),
      tg:()=>{S.open.has(id)?S.open.delete(id):S.open.add(id);deps.render();},
      pf:()=>{S.pf=id;deps.render();}}[k];
    if(f)f();
  }

  /* ---------- telas ---------- */
  const mais=(a,label)=>'<button type="button" class="mais" data-adm="'+esc(a)+'" aria-haspopup="menu" aria-expanded="false" aria-label="Mais ações: '+esc(label)+'">'+IC.mais+'</button>';
  const who=(pid)=>'<button type="button" class="nmb" data-ad="person|'+esc(pid)+'">'+esc(pname(pid))+'</button>';
  function vStructure(){
    if(!S.open){S.open=new Set();const first=activeTeams()[0];if(first)S.open.add(first.id);}
    const nArq=D.teams.filter(t=>t.archivedOn).length+D.verticals.filter(v=>v.archivedOn).length;
    const loose=D.people.filter(p=>!isOff(p)&&!cur(p));
    let h='<p class="intro">Hierarquia fixa <b>Vertical → Time → Pessoa</b>. O <b>gestor da vertical</b> e o <b>gestor do time</b> habilitam a visão de coaching. Remover ou mover uma pessoa encerra o vínculo numa data: os períodos anteriores ficam com o time da época (<b>as-of-event</b>).</p>'+
      '<div class="barra"><button type="button" class="bt pri" data-ad="newv|">Nova vertical</button><button type="button" class="bt" data-ad="newt|">Novo time</button><button type="button" class="bt" data-ad="newp|">Nova pessoa</button><span class="esp"></span>'+
      (nArq?'<label class="chk"><input type="checkbox" id="admArq"'+(S.arq?" checked":"")+'>Mostrar arquivados ('+nArq+')</label>':'')+'</div>';
    if(loose.length)h+='<section class="semtime" aria-label="Pessoas sem time"><h2>'+np(loose.length,"pessoa sem time","pessoas sem time")+'</h2><p>O trabalho delas continua sendo guardado, mas não conta para nenhum time e derruba a cobertura de atribuição.</p><div style="margin-top:8px">'+
      loose.map(p=>{const ls=lastStay(p);return '<div class="pl"><span>'+who(p.id)+'</span><span class="q">'+(ls&&ls.end?'sem time desde '+br(addDays(ls.end,1))+' · antes em '+esc(tname(ls.teamId)):'nunca esteve em um time')+'</span><span class="ac"><button type="button" class="bt s" data-ad="join|'+esc(p.id)+'">Colocar em um time</button>'+mais("mp|"+p.id,p.name)+'</span></div>';}).join("")+'</div></section>';
    const vs=D.verticals.filter(v=>S.arq||!v.archivedOn);
    if(!vs.length)h+='<div class="tw2" style="margin-top:14px"><div class="vazio2">Nenhuma vertical cadastrada. Comece por “Nova vertical”.</div></div>';
    vs.forEach(v=>{
      const ts=D.teams.filter(t=>t.verticalId===v.id&&(S.arq||!t.archivedOn)),act=ts.filter(t=>!t.archivedOn);
      const nPeople=act.reduce((s,t)=>s+members(t.id).length,0);
      h+='<section class="vert'+(v.archivedOn?" arq":"")+'"><div class="vh"><h2>'+esc(v.name)+(v.archivedOn?'<span class="tag off">arquivada em '+br(v.archivedOn)+'</span>':'')+'</h2>'+
        '<span class="meta">Gestor da vertical: <b>'+esc(pname(v.managerId))+'</b></span><span class="meta">'+np(act.length,"time","times")+' · '+np(nPeople,"pessoa","pessoas")+'</span><span class="esp"></span>'+
        (v.archivedOn?'<button type="button" class="bt s" data-ad="resv|'+esc(v.id)+'">Restaurar</button>':mais("mv|"+v.id,v.name))+'</div>';
      if(!ts.length)h+='<div class="tm"><div class="vazio2">Sem times — use “Novo time” para adicionar.</div></div>';
      ts.forEach(t=>{
        const ms=members(t.id),rs=D.repos.filter(r=>r.teamId===t.id).length,ab=S.open.has(t.id);
        h+='<div class="tm'+(ab?" ab":"")+'"><div class="trow" data-ad="tg|'+esc(t.id)+'" role="button" tabindex="0" aria-expanded="'+ab+'">'+IC.cv+
          '<span class="tn">'+esc(t.name)+(t.archivedOn?'<span class="tag off">arquivado em '+br(t.archivedOn)+'</span>':'')+'</span>'+
          '<span class="gst">Gestor do time: '+esc(pname(t.managerId))+'</span><span class="cnt">'+np(ms.length,"pessoa","pessoas")+' · '+np(rs,"repositório","repositórios")+'</span>'+
          '<span>'+(t.archivedOn?'<button type="button" class="bt s" data-ad="rest|'+esc(t.id)+'">Restaurar</button>':mais("mt|"+t.id,t.name))+'</span></div><div class="pp">'+
          (ms.length?ms.map(p=>'<div class="pl"><span>'+who(p.id)+(t.managerId===p.id?'<span class="tag g">gestor(a)</span>':'')+'</span><span class="q">no time desde '+br(cur(p).start)+'</span>'+
            '<span class="ac"><button type="button" class="bt s" data-ad="move|'+esc(p.id)+'">Mover</button><button type="button" class="bt s" data-ad="leave|'+esc(p.id)+'">Remover do time</button>'+mais("mp|"+p.id,p.name)+'</span></div>').join("")
            :'<div class="pl"><span class="q">'+(t.archivedOn?"Time arquivado: ninguém vinculado hoje. O histórico continua nos períodos até "+br(t.archivedOn)+".":"Ninguém neste time.")+'</span></div>')+
          (t.archivedOn?'':'<div class="pl-add"><button type="button" class="lnk" data-ad="newp|'+esc(t.id)+'">Adicionar pessoa a '+esc(t.name)+'</button></div>')+'</div></div>';
      });
      h+='</section>';
    });
    return h;
  }
  const PF={ativas:p=>!isOff(p),semtime:p=>!isOff(p)&&!cur(p),desativadas:p=>isOff(p),todas:()=>true};
  function vPeople(){
    const q=S.q.trim().toLowerCase();
    const list=D.people.filter(PF[S.pf]).filter(p=>!q||(p.name+" "+(p.email||"")).toLowerCase().indexOf(q)>=0).sort((a,b)=>a.name.localeCompare(b.name,"pt-BR"));
    let h='<p class="intro">Todas as pessoas medidas, com o time atual e o que está ligado a cada uma. <b>Pessoa</b> é quem produz trabalho; <b>conta</b> é quem entra na plataforma (aba Usuários). Abra uma pessoa para ver todos os vínculos e os eventos de cada um.</p>'+
      '<div class="barra"><input type="search" id="admQ" placeholder="Buscar por nome ou e-mail" value="'+esc(S.q)+'" aria-label="Buscar pessoa"><span class="seg" role="group" aria-label="Situação">'+
      [["ativas","Ativas"],["semtime","Sem time"],["desativadas","Desativadas"],["todas","Todas"]].map(x=>'<button type="button" data-ad="pf|'+x[0]+'"'+(S.pf===x[0]?' class="on" aria-pressed="true"':' aria-pressed="false"')+'>'+x[1]+' '+D.people.filter(PF[x[0]]).length+'</button>').join("")+
      '</span><span class="esp"></span><button type="button" class="bt pri" data-ad="newp|">Nova pessoa</button></div>';
    if(!list.length)return h+'<div class="tw2"><div class="vazio2">'+(q?'Ninguém encontrado para “'+esc(S.q)+'”.':S.pf==="semtime"?"Ninguém sem time: todo mundo ativo está em um time.":S.pf==="desativadas"?"Nenhuma pessoa desativada.":"Nenhuma pessoa cadastrada.")+'</div></div>';
    return h+'<div class="tw2"><table class="t"><thead><tr><th>Pessoa</th><th>Time atual</th><th>Gestão</th><th class="num">Identidades</th><th>Conta</th><th><span class="sr">Ações</span></th></tr></thead><tbody>'+
      list.map(p=>{const m=cur(p),a=acct(p.id),mg=manages(p.id);
        return '<tr'+(isOff(p)?' class="inat"':'')+'><td><button type="button" class="nmb" style="font-weight:500" data-ad="person|'+esc(p.id)+'">'+esc(p.name)+'</button><small>'+(esc(p.email)||"sem e-mail")+'</small></td>'+
          '<td>'+(isOff(p)?'<span class="tag off solo">desativada em '+br(p.deactivatedOn)+'</span>':m?esc(tname(m.teamId))+'<small>desde '+br(m.start)+'</small>':'<span class="tag conv solo">sem time</span>')+'</td>'+
          '<td>'+(mg.length?mg.map(x=>esc(x.name)).join(", "):'<span class="mut">—</span>')+'</td><td class="num">'+idsOf(p.id).length+'</td>'+
          '<td>'+(a?esc(ROLE[a.role]||a.role)+'<small>'+esc((STATUS[a.status]||a.status).toLowerCase())+'</small>':'<span class="mut">sem conta</span>')+'</td>'+
          '<td class="ac">'+mais("mp|"+p.id,p.name)+'</td></tr>';}).join("")+'</tbody></table></div>';
  }
  function vUsers(){
    return '<p class="intro">Contas de login da plataforma (email · senha · perfil). O vínculo a uma <b>Pessoa</b> define o escopo/RBAC do que a conta enxerga. Desativar bloqueia o acesso e pode ser desfeito; excluir apaga o login.</p>'+
      '<div class="barra"><button type="button" class="bt pri" data-ad="newu|">Novo usuário</button></div>'+
      '<div class="tw2"><table class="t"><thead><tr><th>Nome</th><th>Email</th><th>Perfil</th><th>Status</th><th>Pessoa vinculada</th><th>Último acesso</th><th><span class="sr">Ações</span></th></tr></thead><tbody>'+
      D.users.map(u=>'<tr'+(u.status==="disabled"?' class="inat"':'')+'><td>'+esc(u.name)+(isMe(u)?'<span class="tag">você</span>':'')+'</td><td><span class="code">'+esc(u.email)+'</span></td>'+
        '<td>'+esc(ROLE[u.role]||u.role)+'</td><td><span class="tag solo '+(STATUS_TAG[u.status]||"")+'">'+esc(STATUS[u.status]||u.status)+'</span></td>'+
        '<td>'+(u.personId&&P(u.personId)?who(u.personId):'<span class="mut">—</span>')+'</td><td>'+deps.lastAccess(u.lastLoginAt)+'</td>'+
        '<td class="ac"><button type="button" class="bt s" data-ad="edu|'+esc(u.id)+'">Editar</button><button type="button" class="bt s" data-ad="pwd|'+esc(u.id)+'">Redefinir senha</button>'+mais("mu|"+u.id,u.name)+'</td></tr>').join("")+
      '</tbody></table></div>';
  }
  function when(iso){const d=new Date(iso);return pad(d.getDate())+"/"+pad(d.getMonth()+1)+"/"+d.getFullYear()+" "+pad(d.getHours())+":"+pad(d.getMinutes());}
  function vHistory(){
    const intro='<p class="intro">Toda mudança de estrutura, pessoas, contas e repositórios feita no Admin: quem fez, quando e o que mudou. É um registro, somente leitura — desfazer existe só no aviso que aparece logo depois da mudança.</p>';
    if(!S.audit){
      if(!S.auditLoading){S.auditLoading=true;deps.jget("/api/admin/audit").then(a=>{S.audit=a;}).catch(()=>{S.audit=[];}).then(()=>{S.auditLoading=false;deps.render();});}
      return intro+'<div class="tw2" style="margin-top:16px"><div class="vazio2">Carregando o histórico…</div></div>';
    }
    if(!S.audit.length)return intro+'<div class="tw2" style="margin-top:16px"><div class="vazio2">Nenhuma mudança registrada ainda. As próximas alterações feitas no Admin aparecem aqui.</div></div>';
    return intro+'<div class="tw2" style="margin-top:16px"><table class="t"><thead><tr><th>Quando</th><th>Quem</th><th>Ação</th><th>Alvo</th><th>Detalhe</th><th>Situação</th></tr></thead><tbody>'+
      S.audit.map(e=>'<tr><td style="white-space:nowrap">'+when(e.occurredAt)+'</td><td style="white-space:nowrap">'+(esc(e.actorName)||'<span class="mut">—</span>')+'</td><td>'+esc(ACTION[e.action]||e.action)+'</td>'+
        '<td><b style="font-weight:500">'+esc(e.targetName||e.targetId||"")+'</b></td><td class="mut sm">'+esc(e.detail)+'</td>'+
        '<td class="mut sm">'+(e.undone?"desfeita":IRREVERSIBLE[e.action]?"irreversível":"")+'</td></tr>').join("")+'</tbody></table></div>';
  }
  function view(tab){
    if(!deps)return "";
    return ({structure:vStructure,people:vPeople,users:vUsers,history:vHistory}[tab]||vStructure)();
  }

  /* ---------- detalhe da pessoa ---------- */
  function openPerson(pid){
    const p=P(pid);if(!p){closeDrawer();return;}
    S.drawer=pid;const m=cur(p),a=acct(pid),mg=manages(pid),ids=idsOf(pid);
    const w=el("admDw","adm adm-dw",n=>{n.setAttribute("role","dialog");n.setAttribute("aria-label","Detalhe da pessoa");});
    const sc=el("admDwScrim","adm-dwscrim",n=>{n.onclick=closeDrawer;});
    const stays=(p.memberships||[]).slice().sort((x,y)=>x.start<y.start?1:-1);
    w.innerHTML='<div class="top"><div><h2>'+esc(p.name)+'</h2><p class="mut" style="margin-top:2px">'+(esc(p.email)||"sem e-mail")+'</p></div><button type="button" class="ic" data-ad="dw" aria-label="Fechar">'+IC.x+'</button></div>'+
      '<p style="margin-top:10px">'+(isOff(p)?'<span class="tag off solo">desativada em '+br(p.deactivatedOn)+'</span>':m?'<span class="tag ok solo">ativa</span> em '+esc(tname(m.teamId)):'<span class="tag conv solo">sem time</span>')+'</p>'+
      '<h3>Vínculos de time</h3>'+(stays.length?stays.map((x,i)=>{const t=T(x.teamId);return '<div class="vinc'+(x.end?"":" at")+(i?"":" um")+'"><i></i><span>'+esc(tname(x.teamId))+(t&&t.archivedOn?'<span class="tag off">arquivado</span>':'')+'<small>'+br(x.start)+' – '+(x.end?br(x.end):"hoje")+'</small></span><span class="n" data-stay="'+esc(x.teamId+"|"+x.start)+'">…</span></div>';}).join(""):'<p class="mut">Nenhum vínculo.</p>')+
      '<p class="card-note" style="margin-top:6px">Cada evento fica com o time do vínculo em vigor na data em que aconteceu.</p>'+
      '<h3>O que está ligado a esta pessoa</h3><dl class="ficha"><dt>Gestão</dt><dd>'+(mg.length?mg.map(x=>(x.level==="team"?"Time ":"Vertical ")+esc(x.name)).join(", "):"nenhuma")+'</dd>'+
      '<dt>Conta de acesso</dt><dd>'+(a?esc(a.email)+" · "+esc(ROLE[a.role]||a.role)+" · "+esc((STATUS[a.status]||a.status).toLowerCase()):"sem conta")+'</dd>'+
      '<dt>Identidades de commit</dt><dd>'+(ids.length?ids.map(i=>'<span class="code">'+esc(i.identity)+'</span>').join(" "):"nenhuma")+'</dd>'+
      '<dt>Eventos atribuídos</dt><dd id="admDwEv">…</dd></dl>'+
      '<h3>Ações</h3><div class="acs">'+(isOff(p)?'<button type="button" class="bt pri" data-ad="on|'+esc(pid)+'">Reativar</button>':
        (m?'<button type="button" class="bt" data-ad="move|'+esc(pid)+'">Mover para outro time</button><button type="button" class="bt" data-ad="leave|'+esc(pid)+'">Remover do time</button>':'<button type="button" class="bt pri" data-ad="join|'+esc(pid)+'">Colocar em um time</button>')+
        '<button type="button" class="bt perigo" data-ad="off|'+esc(pid)+'">Desativar pessoa</button>')+
      '<button type="button" class="bt perigo" data-ad="delp|'+esc(pid)+'">Excluir cadastro</button></div>';
    w.classList.add("on");sc.classList.add("on");
    impact("people/"+enc(pid)).then(imp=>{
      if(S.drawer!==pid||!$("admDwEv"))return;
      $("admDwEv").textContent=num(imp.eventsTotal);
      const by={};imp.stays.forEach(s=>{by[s.teamId+"|"+s.start]=s.events;});
      w.querySelectorAll("[data-stay]").forEach(n=>{const k=by[n.dataset.stay];n.textContent=k==null?"":np(k,"evento","eventos");});
    }).catch(()=>{if($("admDwEv"))$("admDwEv").textContent="não foi possível contar";w.querySelectorAll("[data-stay]").forEach(n=>{n.textContent="";});});
  }
  function closeDrawer(){S.drawer=null;const w=$("admDw"),sc=$("admDwScrim");if(w)w.classList.remove("on");if(sc)sc.classList.remove("on");}

  /* ---------- eventos (delegados no documento: a tela é redesenhada a cada render) ---------- */
  function onClick(e){
    const mb=e.target.closest("[data-adm]");
    if(mb){e.stopPropagation();if(mb.getAttribute("aria-expanded")==="true"){closePop();return;}pop(mb,menuFor(mb.dataset.adm));return;}
    const inPop=e.target.closest("#admPop");
    const a=e.target.closest("[data-ad]");
    if(!inPop)closePop();
    if(a){if(inPop)closePop();run(a.dataset.ad);return;}
    if(e.target.id==="admDlg")closeDlg();
  }
  function onKey(e){
    if(e.key==="Escape"){
      const p=$("admPop");
      if(p){const from=p._from;closePop();if(from)from.focus();e.stopPropagation();}
      else if($("admDlg")&&$("admDlg").classList.contains("on")){closeDlg();e.stopPropagation();}
      else if(S.drawer){closeDrawer();e.stopPropagation();}
      return;
    }
    if((e.key==="Enter"||e.key===" ")&&e.target.matches&&e.target.matches('.adm .trow')){e.preventDefault();run(e.target.dataset.ad);}
    if((e.key==="ArrowDown"||e.key==="ArrowUp")&&e.target.closest&&e.target.closest("#admPop")){
      e.preventDefault();const bs=Array.from($("admPop").querySelectorAll("button")),i=bs.indexOf(document.activeElement);
      bs[(i+(e.key==="ArrowDown"?1:bs.length-1))%bs.length].focus();
    }
  }
  function onInput(e){
    if(e.target.id==="admQ"){S.q=e.target.value;const pos=e.target.selectionStart;deps.render();const i=$("admQ");if(i){i.focus();try{i.setSelectionRange(pos,pos);}catch(x){/* search não aceita seleção em todo navegador */}}}
  }
  function onChange(e){if(e.target.id==="admArq"){S.arq=e.target.checked;deps.render();}}

  function init(d){
    if(deps)return;deps=d;
    document.addEventListener("click",onClick);
    document.addEventListener("keydown",onKey,true);
    document.addEventListener("input",onInput);
    document.addEventListener("change",onChange);
  }
  function setData(d){D=Object.assign({verticals:[],teams:[],people:[],users:[],repos:[],identities:[],me:null},d);}
  /* Fora do Admin nada disto deve ficar aberto. */
  function leave(){closePop();closeDlg();closeDrawer();}

  window.EPAdmin={init,setData,view,confirmRepo,leave,
    deactivated:()=>D.people.filter(isOff).map(p=>p.name),
    archivedTeam:(id)=>{const t=T(id);return !!(t&&t.archivedOn);},
    teamName:tname};
})();
