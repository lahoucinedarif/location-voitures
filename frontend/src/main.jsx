import React,{useEffect,useState,useRef} from 'react'
import {createRoot} from 'react-dom/client'
import {Car} from './Artwork'
import Workspace,{tabs} from './Workspace'
import RentalDates,{validRange} from './RentalDates'
import {fields,titles,payload,money,date,days,day,roles,methods,states} from './forms'
import './style.css'

async function api(path,authenticated,body,method=body?'POST':'GET',bearer){
  const headers={}
  if(authenticated) headers['X-Ait-Brayim-Session']='1'
  if(bearer) headers.Authorization='Bearer '+bearer
  if(body) headers['Content-Type']='application/json'
  let res
  try{res=await fetch('/api/'+path,{method,headers,credentials:'same-origin',body:body?JSON.stringify(body):undefined})}
  catch{throw Error('Connexion au serveur impossible. Vérifiez votre réseau.')}
  const json=await res.json().catch(()=>null)
  if(res.ok)return json
  const fallback={400:'Vérifiez les champs du formulaire.',401:authenticated?'Session expirée. Reconnectez-vous.':'Adresse e-mail ou mot de passe incorrect.',403:'Accès refusé.',404:'Élément introuvable.',409:'Cette adresse e-mail est déjà utilisée.',500:'Erreur interne.',502:'Passerelle inaccessible. Vérifiez le lancement des services.',503:'Service temporairement indisponible. Réessayez dans un instant.'}
  const message=res.status===401?fallback[401]:json?.detail||fallback[res.status]||'Opération impossible.'
  throw Object.assign(Error(message),{expired:authenticated&&res.status===401})
}
const blank={catalog:[],categories:[],accounts:[],clients:[],fleet:[],bookings:[],users:[],contracts:[],payments:[]}
const defaults={group:'categories',vehicle:'vehicles',client:'clients',booking:'reservations'}
function dossierMessage(profile,loading,error){
  if(loading)return 'Vérification du dossier…'
  if(profile?.pending)return 'Dossier en attente de validation par l’agence.'
  if(profile?.id)return 'Dossier désactivé. Demandez à l’agence de le réactiver, puis actualisez votre dossier pour réserver.'
  if(error)return 'Impossible de vérifier votre dossier.'
  return 'Complétez votre dossier une seule fois. L’agence vérifiera vos informations avant la première réservation.'
}
function App(){
  const [user,setUser]=useState(null)
  const [restoring,setRestoring]=useState(true)
  const [tab,setTab]=useState('catalog')
  const [data,setData]=useState(blank)
  const [category,filter]=useState('')
  const [range,setRange]=useState(()=>({startDate:day(),endDate:day(3)}))
  const {startDate:start,endDate:end}=range
  const [draft,setDraft]=useState(range)
  const bookingDays=days(draft.startDate,draft.endDate)
  const [available,setAvailable]=useState(null)
  const [modal,setModal]=useState(null)
  const [error,fail]=useState('')
  const [notice,tell]=useState('')
  const [pending,busy]=useState(false)
  const [loading,load]=useState(true)
  const dialog=useRef(null)
  const generation=useRef(0)
  const authenticated=!!user,admin=user?.role==='ADMIN',staff=admin||user?.role==='AGENT'
  const {type,item={}}=modal||{}
  const schema=fields(type,data,item)
  const duration=days(start,end)
  const valid=validRange(range)
  const choosingDates=type==='reserve'||type==='booking'
  const blocked=type==='reserve'&&(!data.profile?.active||loading)
  const catalog=data.catalog.filter(c=>(!category||c.category.label===category)&&(!available||available.includes(c.id)))
  function go(next){setTab(next);fail('');tell('');window.scrollTo(0,0)}
  function open(type,item={}){
    if(type==='booking'||type==='reserve'){
      setDraft(item.startDate?{startDate:item.startDate,endDate:item.endDate}:range)
    }
    fail('');tell('');setModal({type,item})
  }
  function close(){setModal(null);fail('')}
  function clearSession(message=''){
    generation.current++;setUser(null);setAvailable(null);close();setData(blank);go('catalog');tell(message)
  }
  async function logout(message=''){
    busy(true)
    try{
      await api('session',true,null,'DELETE')
      clearSession(message)
    }catch{
      fail('Déconnexion impossible. Vérifiez la connexion au serveur et réessayez.')
    }finally{busy(false)}
  }
  function handle(e){if(e.expired)clearSession(e.message);else fail(e.message)}
  async function refresh(keepAvailability=false){
    const current=++generation.current
    load(true);fail('');if(keepAvailability!==true)setAvailable(null)
    const routes={catalog:'vehicles/catalog',categories:'categories'}
    if(user) routes.bookings='reservations'
    if(staff)Object.assign(routes,{accounts:'users/customers',clients:'clients',fleet:'vehicles',contracts:'contracts',payments:'payments'})
    else if(user)routes.profile='clients/me'
    if(admin)routes.users='users'
    const next={...blank}
    const results=await Promise.allSettled(Object.entries(routes).map(async ([key,path])=>{
      next[key]=await api(path,['catalog','categories'].includes(key)?null:authenticated)
    }))
    if(generation.current!==current)return
    load(false);setData(next)
    const issue=results.find(r=>r.reason?.expired)||results.find(r=>r.reason)
    if(issue)handle(issue.reason)
  }
  useEffect(()=>{
    let cancelled=false
    async function restore(){
      try{
        const session=await api('session',true)
        if(!session)return
        const me=await api('auth/me',true)
        if(cancelled)return
        setUser({...me,...session})
        setTab(me.role==='CLIENT'?'catalog':'home')
      }catch(e){
        if(!cancelled&&!e.expired)tell('Session indisponible. Actualisez la page pour réessayer.')
      }finally{if(!cancelled)setRestoring(false)}
    }
    restore()
    return ()=>{cancelled=true}
  },[])
  useEffect(()=>{
    if(restoring)return
    refresh(true)
    if(!user)return
    const timer=setTimeout(()=>clearSession('Votre session a expiré.'),Math.max(0,user.expiresAt-Date.now()))
    return ()=>clearTimeout(timer)
  },[user,restoring])
  useEffect(()=>{if(modal)dialog.current?.showModal()},[modal])
  async function check(){
    if(!user)return open('login',{resume:'check'})
    busy(true);fail('');tell('')
    try{
      const ids=await api('availability?startDate='+start+'&endDate='+end,authenticated)
      setAvailable(ids)
    }catch(e){handle(e)}finally{busy(false)}
  }
  function choose(car){
    if(!user)return open('login',{car})
    if(staff)return open('booking',{vehicleId:car.id,startDate:start,endDate:end})
    open('reserve',car)
    if(!data.profile?.active)refresh(true)
  }
  async function submit(event){
    event.preventDefault()
    if(pending||blocked||(choosingDates&&!validRange(draft)))return
    busy(true);fail('')
    try{
      const body=payload(event.currentTarget,schema)
      if(type==='booking')Object.assign(body,draft)
      let message='Modifications enregistrées.'
      if(type==='login'||type==='register'){
        const {token}=await api('auth/'+type,null,body)
        const session=await api('session',true,null,'POST',token)
        const me=await api('auth/me',true)
        close();setUser({...me,...session})
        go(me.role==='CLIENT'?'catalog':'home')
        if(item.car && me.role==='CLIENT')open('reserve',item.car)
        if(item.resume==='check'){
          go('catalog')
          setAvailable(await api('availability?startDate='+start+'&endDate='+end,true))
        }
        return
      }
      if(type==='password'){
        await api('auth/password',authenticated,body,'PUT')
        return logout('Mot de passe modifié. Reconnectez-vous.')
      }else if(type==='application'){
        await api('clients/me',authenticated,{...body,accountId:user.id,active:false})
        message='Dossier transmis. Après validation par l’agence, vous pourrez réserver en ligne.'
      }else if(type==='user'){
        const {role,...account}=body
        await api('users',authenticated,{role,account});message='Utilisateur créé.'
      }else if(type==='customer'){
        await api('auth/register',null,body);message='Compte créé. Vous pouvez maintenant ouvrir son dossier.'
      }else if(type==='update'){
        await api('users/'+item.id,authenticated,body,'PUT')
        if(user.id===item.id)return logout('Compte modifié. Reconnectez-vous.')
      }else if(defaults[type]){
        const path=defaults[type]+(item.id?'/'+item.id:'')
        await api(path,authenticated,body,item.id?'PUT':'POST')
        if(type==='booking')message='Réservation enregistrée.'
        if(type==='client')message=body.active?'Dossier client actif.':'Dossier désactivé. Ce client ne peut pas réserver.'
      }else if(type==='reserve'){
        const b=await api('reservations',authenticated,{vehicleId:item.id,...draft})
        setRange(draft)
        go('bookings');message='Réservation R-'+b.id+' confirmée · '+money(b.total)
      }else if(type==='cancel'||type==='remove'){
        await api((type==='cancel'?'reservations/':'categories/')+item.id,authenticated,null,'DELETE')
        message=type==='cancel'?'Réservation annulée.':'Catégorie supprimée.'
      }else if(type==='start'){
        const contract=await api('contracts',authenticated,{...body,reservationId:item.reservationId})
        go('contracts');message='Contrat C-'+contract.id+' établi.'
      }else if(type==='finish'){
        const c=await api('contracts/'+item.id+'/return',authenticated,body)
        message=c.status==='RETURNING'?'Retour enregistré. Synchronisation en cours.':'Retour enregistré · Total '+money(c.total)
      }else if(type==='pay'){
        const p=await api('payments',authenticated,{...body,contractId:item.contractId,requestId:item.requestId})
        go('payments');message='Règlement enregistré · Reçu P-'+p.id
      }
      close();tell(message);await refresh()
    }catch(e){handle(e)}finally{busy(false)}
  }
  if(restoring)return <main className="wrap"><p role="status">Chargement de votre espace…</p></main>
  const problem=error&&<div role="alert" className="error">{error} {!modal&&<button className="link" onClick={refresh}>Réessayer</button>}</div>
  const readOnly=['document','receipt','profile'].includes(type)
  return <>
    <header><div className="wrap top">
      <button className="brand" onClick={()=>go('catalog')} aria-label="ait-brayim-location accueil">
        <svg width="39" height="35" viewBox="0 0 40 36" aria-hidden="true"><path fill="#087463" d="M0 31L17 2H24L7 31ZM13 31L26 9L40 31H31L26 22L21 31Z"/></svg>
        ait-brayim-<span>location</span></button>
      {user&&<nav><button className={tab==='catalog'?'selected':''} onClick={()=>go('catalog')}>Catalogue</button>
        {user&&!staff&&<button className={tab==='bookings'?'selected':''} onClick={()=>go('bookings')}>Mes réservations</button>}
        {staff&&<button className={tab!=='catalog'?'selected':''} onClick={()=>go('home')}>Agence</button>}
      </nav>}
      <div className="actions">{user?<><button className="outline" onClick={()=>open('profile')}>{user.name.split(' ')[0]} · {roles[user.role]}</button><button className="link" disabled={pending} onClick={()=>logout()}>Déconnexion</button></>:<><button className="link" onClick={()=>open('login')}>Connexion</button><button onClick={()=>open('register')}>Créer un compte</button></>}</div>
    </div></header>
    {staff&&tab!=='catalog'&&<nav className="subnav wrap">{Object.entries(tabs).filter(([key])=>admin||key!=='users').map(([key,label])=><button key={key} className={tab===key?'selected':''} onClick={()=>go(key)}>{label}</button>)}</nav>}
    <main>
      <div className="wrap">{!modal&&problem}{notice&&<div className="notice" role="status">{notice}</div>}</div>
      {tab==='catalog'?<>
        <section className="hero wrap"><Car brand="Dacia" model="Duster" hero/>
          <div className="pitch"><p className="eyebrow">Location de voitures · Agadir</p>
            <h1>Le Maroc,<br/><em>à votre rythme.</em></h1>
            <p>Choisissez vos dates et trouvez votre voiture au départ d’Agadir.</p>
          </div>
        </section>
        <section className="wrap">
          <div className="dates">
            <RentalDates range={range} disabled={pending} onChange={value=>{setRange(value);setAvailable(null);fail('')}}/>
            <label>Catégorie<select value={category} onChange={e=>filter(e.target.value)}><option value="">Toutes les catégories</option>{data.categories.map(c=><option key={c.id}>{c.label}</option>)}</select></label>
            <button onClick={check} disabled={pending||!valid}>{pending?'Recherche…':'Voir les disponibilités →'}</button>
          </div>
          {!valid&&<p className="error">Choisissez une date de retour après le départ et un départ à partir d’aujourd’hui.</p>}
          <div className="row"><h2>{available?'Véhicules disponibles':'Notre parc'} <sup>{catalog.length}</sup></h2>
            {available?<button className="link" onClick={()=>setAvailable(null)}>Voir tout le parc</button>:<span>Tarifs en MAD · TTC</span>}</div>
          <div className="grid">{catalog.map(c=><article key={c.id}>
            <div className="art"><span className="badge">{c.category.label}</span><Car brand={c.brand} model={c.model}/></div>
            <div className="details"><h3>{c.brand} {c.model}</h3><p>{c.transmission} · {c.fuel} · {c.seats} places</p>
            <div className="row"><div><strong>{money(c.price)}</strong> / jour
              <small>{valid?money(c.price*duration)+' pour '+duration+' j':'Sélectionnez vos dates'}</small></div>
              <button disabled={!valid||loading} onClick={()=>choose(c)}>Réserver ↗</button></div></div>
          </article>)}</div>
          {!catalog.length&&<p className="empty">{loading?'Chargement du parc…':'Aucun véhicule à afficher pour cette sélection.'}</p>}
        </section>
      </>:<Workspace key={tab} {...{tab,go,data,admin,staff,open,refresh}}/>}
    </main>
    <footer className="wrap">ait-brayim-location <span>Agadir, Maroc · <a href="/voitures/credits.txt">Crédits photographiques</a></span></footer>
    {modal&&<dialog key={type} ref={dialog} onCancel={e=>{e.preventDefault();if(!pending)close()}}>
      <form onSubmit={submit}>
        <div className="row"><h2>{titles[type]||({application:'Mon dossier de location',password:'Changer de mot de passe'})[type]|| (type==='document'?'Contrat C-':'Reçu P-')+item.id}</h2>
          <button className="link x" aria-label="Fermer" type="button" onClick={close} disabled={pending}>×</button></div>
        {item.info&&<p>{item.info}</p>}
        {type==='update'&&<p>{item.name} · {item.email}</p>}
        {type==='profile'&&<><p>{user.name} · {roles[user.role]}</p><p>{user.email}</p>
          {!staff&&data.profile?.active&&<p>Dossier client actif · {data.profile.phone}</p>}
          <button type="button" className="outline" onClick={()=>open('password')}>Changer de mot de passe</button></>}
        {type==='reserve'&&<h3>{item.brand} {item.model}</h3>}
        {choosingDates&&<>
          <div className="booking-dates"><RentalDates range={draft} disabled={pending} onChange={value=>{setDraft(value);fail('')}}/></div>
          {!validRange(draft)?<p className="error">Le départ doit être aujourd’hui ou plus tard et le retour au moins un jour après.</p>
            :type==='reserve'&&<p aria-live="polite">{bookingDays} jour{bookingDays>1?'s':''} × {money(item.price)} = <strong>{money(bookingDays*item.price)}</strong></p>}
        </>}
        {((type==='profile'&&!staff&&!data.profile?.active)||blocked)&&<>
          <p className="notice" role="status">{dossierMessage(data.profile,loading,error)}</p>
          {!loading&&(!data.profile?.id&&!error
            ?<button type="button" onClick={()=>open('application',{name:user.name})}>Compléter mon dossier</button>
            :<button type="button" onClick={()=>refresh(true)}>Actualiser mon dossier</button>)}
        </>}
        {type==='client'&&item.pending&&<p className="notice">Vérifiez les justificatifs, puis choisissez « Actif » pour autoriser les réservations. Fermez sans enregistrer pour laisser la demande en attente.</p>}
        {type==='cancel'&&<p>Annuler la réservation R-{item.id} pour {item.vehicle} du {date(item.startDate)} au {date(item.endDate)} ?</p>}
        {type==='remove'&&<p>Supprimer la catégorie « {item.label} » ? Les catégories utilisées sont protégées.</p>}
        {type==='client'&&!item.id&&<p>Si le compte manque, utilisez « + Compte client » dans l’espace Clients.</p>}
        {type==='pay'&&<p>Solde de {money(item.amount)}. Confirmez uniquement un paiement déjà reçu.</p>}
        {type==='document'&&<>
          <p>ait-brayim-location · Agadir · {states[item.status]}</p><h3>{item.vehicle} · {item.customer}</h3>
          {item.extraDriver&&<p>Second conducteur · {item.extraDriver}</p>}
          <p>Départ le {date(item.departure)} · {item.startKm} km · {item.startFuel} %</p>
          <p>Retour prévu le {date(item.dueDate)} · {money(item.price)} / jour</p>
          <p>Caution · {money(item.deposit)}</p>
          {item.returned&&<><p>Retour le {date(item.returned)} · {item.endKm} km · {item.endFuel} %</p>
            <p>{item.conditionNote}</p><p>Retard {money(item.lateFee)} · Carburant {money(item.fuelFee)} · Dommages {money(item.damageFee)}</p></>}
          <strong>Total · {money(item.total)}</strong><p>Signatures du client et de l’agence</p>
        </>}
        {type==='receipt'&&<><p>ait-brayim-location · Agadir · {new Date(item.paidAt).toLocaleString('fr-FR')}</p>
          <p>Contrat C-{item.contractId} · {data.contracts.find(c=>c.id===item.contractId)?.customer}</p><h3>{money(item.amount)} · {methods[item.method]}</h3></>}
        <div className={schema.length>5?'inputs two':'inputs'}>{schema.map(([key,label,config={}])=>{
          const {options,optional,locked,defaultValue,...attrs}=config
          const review=type==='client'&&item.pending&&key==='active'
          const props={name:key,required:!optional,defaultValue:review?'':item[key]??defaultValue??(options&&!optional?Object.keys(options)[0]:'')}
          return <label key={key}>{label}
            {options?<select {...props} disabled={locked}>{review&&<option value="" disabled>Choisir un état</option>}{optional&&<option value="">Aucun</option>}{Object.entries(options).map(([value,name])=><option key={value} value={value}>{name}</option>)}</select>
              :<input {...props} {...attrs}/>}
          </label>
        })}</div>
        {schema.some(([k])=>k==='password')&&type!=='login'&&<small>Mot de passe de 10 caractères minimum, 72 octets maximum.</small>}
        {problem}
        {!readOnly&&!blocked&&<button className="submit" disabled={pending||(choosingDates&&!validRange(draft))}>{pending?'En cours…':({login:'Se connecter',register:'Créer mon compte',reserve:'Confirmer',cancel:'Oui, annuler',remove:'Supprimer',pay:'Confirmer le règlement'})[type]||'Enregistrer'}</button>}
        {['receipt','document'].includes(type)&&<button type="button" className="submit" onClick={()=>window.print()}>Imprimer / PDF</button>}
        {['login','register'].includes(type)&&<button type="button" className="link switch" disabled={pending} onClick={()=>open(type==='login'?'register':'login',item)}>{type==='login'?'Créer un compte':'Déjà inscrit ? Se connecter'}</button>}
      </form>
    </dialog>}
  </>
}
createRoot(document.getElementById('root')).render(<App/>)
