import React,{useState} from 'react'
import {day,date,roles,states,methods,money} from './forms'
export const tabs={home:'Vue d’ensemble',clients:'Clients',bookings:'Réservations',contracts:'Contrats',payments:'Paiements',fleet:'Parc auto',users:'Utilisateurs'}
export const remaining=(c,payments)=>Number((c.total-payments.filter(p=>p.contractId===c.id).reduce((sum,p)=>sum+p.amount,0)).toFixed(2))
function Status({value}){return <span className={'badge '+value}>{states[value]}</span>}
function Table({headers,rows}) {
  if (!rows.length) return <p className="empty">Aucun élément à afficher.</p>
  return <div className="tablebox"><table><thead><tr>{headers.map(h=><th key={h}>{h}</th>)}</tr></thead>
    <tbody>{rows.map(([key,...row])=><tr key={key}>{row.map((cell,i)=><td key={i}>{cell}</td>)}</tr>)}</tbody></table></div>
}
export default function Workspace({tab,go,data:d,admin,staff,open,refresh}) {
  const [query,search]=useState('')
  const matches=(...values)=>values.join(' ').toLowerCase().includes(query.toLowerCase().trim())
  const bookings=d.bookings.filter(b=>matches(b.customer,b.vehicle,b.id)).toReversed()
  const car=id=>d.fleet.find(x=>x.id===id)
  const contracts=d.contracts.filter(c=>matches(c.customer,c.vehicle,c.id)).toReversed()
  const adminButtons=admin&&<button onClick={()=>open('vehicle',{km:0})}>+ Véhicule</button>
  const strip=<div className="actions">
    {tab==='users'&&<button onClick={()=>open('user',{role:'AGENT'})}>+ Utilisateur</button>}
    {tab==='fleet'&&adminButtons}
    {tab==='clients'&&<><button className="outline" onClick={()=>open('customer')}>+ Compte client</button><button onClick={()=>open('client')}>+ Dossier</button></>}
    {tab==='bookings'&&<button onClick={()=>staff?open('booking',{startDate:day(),endDate:day(3)}):go('catalog')}>+ Réservation</button>}
    <button className="outline" onClick={refresh}>Actualiser</button>
  </div>
  function bookingRows(list){
    return <Table headers={['Référence','Véhicule','Période','Montant','État','Actions']} rows={list.map(b=>[
      b.id,<><b>R-{b.id}</b><small>{b.customer}</small></>,b.vehicle,<>{date(b.startDate)}<small>au {date(b.endDate)}</small></>,money(b.total),<Status value={b.status}/>,
      b.status==='CONFIRMED'?<div className="actions">
        {staff&&b.startDate<=day()&&day()<b.endDate&&<button onClick={()=>open('start',{reservationId:b.id,km:car(b.vehicleId)?.km,info:b.vehicle+' · '+b.customer})}>Départ</button>}
        {b.startDate>=day()&&<>{staff&&<button className="outline" onClick={()=>open('booking',b)}>Modifier</button>}<button className="link danger" onClick={()=>open('cancel',b)}>Annuler</button></>}
      </div>:'—'
    ])}/>
  }
  const due=d.contracts.filter(c=>c.status==='CLOSED'&&remaining(c,d.payments)>0)
  const paymentButton=c=><button onClick={()=>open('pay',{contractId:c.id,info:c.customer+' · C-'+c.id,requestId:crypto.randomUUID(),amount:remaining(c,d.payments)})}>Encaisser</button>
  return <section className="workspace wrap">
    <div className="row"><div><p className="eyebrow">{staff?'Gestion de l’agence':'Espace client'}</p><h1>{!staff?'Mes réservations':tabs[tab]}</h1></div>{strip}</div>
    {tab!=='home'&&<input className="search" type="search" placeholder="Rechercher…" aria-label="Rechercher" value={query} onChange={e=>search(e.target.value)}/>}
    {tab==='home'&&<>
      <div className="metrics">{[
        ['Véhicules disponibles',d.fleet.filter(v=>v.status==='AVAILABLE').length,'fleet'],
        ['Réservations confirmées',d.bookings.filter(b=>b.status==='CONFIRMED').length,'bookings'],
        ['Locations en cours',d.contracts.filter(c=>c.status==='ACTIVE').length,'contracts'],
        ['Reste à encaisser',money(due.reduce((s,c)=>s+remaining(c,d.payments),0)),'payments'],
        ...(admin?[['Recettes cumulées',money(d.payments.reduce((s,p)=>s+p.amount,0)),'payments'],['Taux d’occupation',Math.round(100*d.fleet.filter(v=>v.status==='RENTED').length/(d.fleet.filter(v=>v.status!=='INACTIVE').length||1))+' %','fleet']]:[])
      ].map(([title,n,target])=><button key={title} onClick={()=>go(target)}><small>{title} ↗</small><strong>{n}</strong></button>)}</div>
      <div className="row"><h2>Dernières réservations</h2><button className="link" onClick={()=>go('bookings')}>Tout voir →</button></div>{bookingRows(bookings.slice(0,6))}
    </>}
    {tab==='bookings'&&bookingRows(bookings)}
    {tab==='clients'&&<>
      <p>Choisissez un compte inscrit pour créer son dossier. Pour un nouveau client, créez d’abord le compte.</p>
      <Table headers={['Client','Contact','CIN','Permis','Dossier','Action']} rows={d.clients.filter(c=>matches(c.name,c.cin,c.phone,c.licence)).map(c=>[c.id,c.name,c.phone,c.cin,<>{c.licence}<small>Expire le {date(c.licenceExpiry)}</small></>,c.pending?'En attente':c.active?'Actif':'Désactivé',<button onClick={()=>open('client',c)}>{c.pending?'Vérifier':'Ouvrir'}</button>])}/>
    </>}
    {tab==='fleet'&&<>
      <Table headers={['Véhicule','Immatriculation','Catégorie','Kilométrage','Prix / jour','État','']} rows={d.fleet.filter(c=>matches(c.brand,c.model,c.plate,c.category.label)).map(c=>[c.id,c.brand+' '+c.model,c.plate,c.category.label,c.km+' km',money(c.price),<Status value={c.status}/>,admin&&c.status!=='RENTED'&&<button onClick={()=>open('vehicle',{...c,categoryId:c.category.id})}>Modifier</button>])}/>
      {admin&&<><div className="row"><h2>Catégories</h2><button onClick={()=>open('group')}>+ Catégorie</button></div>
        <Table headers={['Nom','Description','Actions']} rows={d.categories.map(c=>[c.id,c.label,c.description,<div className="actions"><button className="outline" onClick={()=>open('group',c)}>Modifier</button><button className="link danger" onClick={()=>open('remove',c)}>Supprimer</button></div>])}/></>}
    </>}
    {tab==='users'&&<Table headers={['Nom','E-mail','Rôle','État','Action']} rows={d.users.filter(u=>matches(u.name,u.email,u.role)).map(u=>[u.id,u.name,u.email,roles[u.role],u.active?'Actif':'Désactivé',<button onClick={()=>open('update',u)}>Gérer</button>])}/>}
    {tab==='contracts'&&<>
      <p>Pour établir un contrat, ouvrez une réservation confirmée et cliquez sur « Départ » pendant la période réservée.</p>
      <Table headers={['Contrat','Véhicule','Départ','Retour','Total','État','Actions']} rows={contracts.map(c=>[c.id,<><b>C-{c.id}</b><small>{c.customer}</small></>,c.vehicle,date(c.departure),date(c.returned||c.dueDate),money(c.total),<Status value={c.status}/>,
        <div className="actions"><button className="outline" onClick={()=>open('document',c)}>Détails</button>
          {c.status==='ACTIVE'&&<button onClick={()=>open('finish',{id:c.id,km:c.startKm,fuel:c.startFuel,info:c.vehicle+' · '+c.customer})}>Retour</button>}
          {c.status==='CLOSED'&&remaining(c,d.payments)>0&&paymentButton(c)}</div>])}/>
    </>}
    {tab==='payments'&&<>
      <h2>Soldes à régler</h2><Table headers={['Contrat','Client','Total','Solde','Action']} rows={due.filter(c=>matches(c.id,c.customer)).map(c=>[c.id,'C-'+c.id,c.customer,money(c.total),money(remaining(c,d.payments)),paymentButton(c)])}/>
      <h2>Historique des règlements</h2><Table headers={['Reçu','Contrat','Date','Mode','Montant','Action']} rows={d.payments.filter(p=>matches(p.id,p.contractId,methods[p.method])).toReversed().map(p=>[p.id,'P-'+p.id,'C-'+p.contractId,new Date(p.paidAt).toLocaleString('fr-FR'),methods[p.method],money(p.amount),<button onClick={()=>open('receipt',p)}>Reçu</button>])}/>
    </>}
  </section>
}
