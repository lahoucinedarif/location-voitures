export const roles={CLIENT:'Client',AGENT:'Agent',ADMIN:'Administrateur'}
export const methods={CASH:'Espèces',CARD:'Carte bancaire',TRANSFER:'Virement'}
export const fleetStates={AVAILABLE:'Disponible',MAINTENANCE:'En entretien',INACTIVE:'Hors service'}
export const states={...fleetStates,RENTED:'Loué',CONFIRMED:'Confirmée',ACTIVE:'En cours',CANCELLED:'Annulé',PENDING:'En attente',RETURNING:'Retour en cours',CLOSED:'Clôturé',PAID:'Soldé'}
export const money=n=>Number(n).toLocaleString('fr-MA',{maximumFractionDigits:2})+' MAD'
export const date=d=>new Date(d+'T12:00:00').toLocaleDateString('fr-FR')
export const day=(offset=0)=>new Date(Date.now()+offset*86400000).toLocaleDateString('sv-SE',{timeZone:'Africa/Casablanca'})
export const days=(a,b)=>(Date.parse(b)-Date.parse(a))/86400000
const options=(list,label)=>Object.fromEntries(list.map(x=>[x.id,label(x)]))
const amount={type:'number',min:0,step:'0.01',defaultValue:0}
const km=['km','Kilométrage (km)',{type:'number',min:0}]
const fuel=['fuel','Carburant (%)',{type:'number',min:0,max:100,defaultValue:100}]
const active=['active','État',{options:{true:'Actif',false:'Désactivé'}}]
const role=['role','Rôle',{options:roles}]
const password=['password','Mot de passe',{type:'password',minLength:10,maxLength:72,autoComplete:'new-password'}]
const email=['email','Adresse e-mail',{type:'email',autoComplete:'email',maxLength:254}]
const name=['name','Nom complet',{maxLength:80}]
const account=[name,email,password]
const textDate={type:'date'}
export function fields(type,data,item) {
  if(type==='application')return fields('client',data,item).slice(1,-1)
  if(type==='password')return [['current','Mot de passe actuel',{type:'password',autoComplete:'current-password'}],['password','Nouveau mot de passe',password[2]]]
  const customers=options(data.clients.filter(x=>x.active||x.id===item.clientId),x=>x.name+' · '+x.cin)
  const choices=options(data.accounts.filter(x=>x.id===item.accountId||!data.clients.some(c=>c.accountId===x.id)),x=>x.name+' · '+x.email)
  return ({
    login:[email,['password','Mot de passe',{type:'password',autoComplete:'current-password'}]],
    register:account,customer:account,user:[...account,role],
    update:[role,active,['password','Nouveau mot de passe (facultatif)',{...password[2],optional:true}]],
    group:[['label','Catégorie',{maxLength:40}],['description','Description',{optional:true,maxLength:200}]],
    vehicle:[['brand','Marque'],['model','Modèle'],['plate','Immatriculation'],['categoryId','Catégorie',{options:options(data.categories,c=>c.label)}],
      ['price','Tarif journalier (MAD)',{...amount,min:1,defaultValue:300}],km,['transmission','Transmission',{options:{Manuelle:'Manuelle',Automatique:'Automatique'}}],
      ['fuel','Motorisation',{options:{Essence:'Essence',Diesel:'Diesel',Hybride:'Hybride',Électrique:'Électrique'}}],
      ['seats','Places',{type:'number',min:1,max:50,defaultValue:5}],['utility','Usage',{options:{false:'Tourisme',true:'Utilitaire'}}],
      ['registration','Mise en circulation',{...textDate,max:day()}],['insurance','Fin d’assurance',textDate],['inspection','Fin de visite technique',textDate],
      ['status','État',{options:fleetStates}]],
    client:[['accountId','Compte client',{options:choices,locked:!!item.id}],name,['phone','Téléphone',{type:'tel'}],['address','Adresse'],
      ['birthDate','Naissance',{...textDate,max:day()}],['cin','CIN'],['identityExpiry','Validité de la CIN',textDate],['licence','N° de permis'],['licenceExpiry','Validité du permis',textDate],active],
    booking:[['clientId','Dossier client',{options:customers}],['vehicleId','Véhicule',{options:options(data.catalog,v=>v.brand+' '+v.model+' · '+money(v.price))}]],
    start:[km,fuel,['deposit','Caution (MAD)',amount],['extraClientId','Second conducteur (facultatif)',{options:customers,optional:true}]],
    finish:[km,fuel,['damageFee','Dommages (MAD)',amount],['fuelFee','Carburant (MAD)',amount],['conditionNote','État du véhicule',{maxLength:250}]],
    pay:[['amount','Montant reçu (MAD)',{...amount,min:0.01,max:item.amount}],['method','Mode de règlement',{options:methods}]]
  })[type]||[]
}

export const titles={login:'Connexion',register:'Créer un compte',customer:'Créer un compte client',user:'Nouvel utilisateur',update:'Gérer le compte',
  group:'Catégorie',vehicle:'Fiche véhicule',client:'Dossier client',booking:'Réservation au comptoir',start:'Départ du véhicule',
  finish:'Retour du véhicule',pay:'Enregistrer un paiement',reserve:'Confirmer la réservation',cancel:'Annuler la réservation',remove:'Supprimer la catégorie',profile:'Mon profil'}
export function payload(form,schema){
  const obj={}
  for (const [key,,config={}] of schema){
    const value=form.elements.namedItem(key).value
    if(config.optional&&!value)continue
    obj[key]=config.type==='number'||key.endsWith('Id')?Number(value):['active','utility'].includes(key)?value==='true':config.type==='password'?value:value.trim()
  }
  if (obj.password && new TextEncoder().encode(obj.password).length>72) throw Error('Le mot de passe dépasse 72 octets.')
  return obj
}
