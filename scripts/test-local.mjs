// À exécuter uniquement après backend.ps1 -TestData (H2 en mémoire).
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {randomUUID} from 'node:crypto'
const [email,password]=readFileSync('target/integration/admin.txt','utf8').trim().split(/\r?\n/)
const base='http://127.0.0.1:8082/api/'
async function req(path,token,body,status=200,method=body?'POST':'GET'){
  const response=await fetch(base+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:body?JSON.stringify(body):undefined})
  const text=await response.text()
  assert.equal(response.status,status,method+' '+path+' '+response.status+' '+(response.ok?'':text.slice(0,220)))
  return text?JSON.parse(text):null
}
const admin=(await req('auth/login',null,{email,password})).token
assert.equal((await req('auth/me',admin)).role,'ADMIN')
const account=name=>({name,email:randomUUID()+'@example.org',password:randomUUID()})
const credentials=account('Agent Test')
const agentUser=await req('users',admin,{account:credentials,role:'AGENT'},201)
const agent=(await req('auth/login',null,credentials)).token
await req('users',agent,null,403)
const user=(await req('auth/register',null,{...account('Test'),role:'ADMIN'},201)).token
const other=(await req('auth/register',null,account('Autre'),201)).token
const profile=await req('auth/me',user)
assert.equal(profile.role,'CLIENT')
await req('clients',user,null,403)
await req('vehicles',user,null,403)
await req('payments',user,null,403)
await req('contracts',user,null,403)
console.log('Comptes et permissions OK')
const cars=await req('vehicles/catalog')
assert.ok(cars.length && !cars[0].plate)
const date=d=>new Date(Date.now()+86400000*d).toLocaleDateString('sv-SE',{timeZone:'Africa/Casablanca'})
const form={name:'Test',accountId:profile.id,cin:randomUUID().slice(0,15),licence:randomUUID().slice(0,15),birthDate:'1990-01-01',identityExpiry:date(90),licenceExpiry:date(90),phone:'0600000000',address:'Agadir',active:true}
const application=await req('clients/me',user,form,201)
assert.ok(application.pending&&!application.active)
const customer=await req('clients/'+application.id,agent,form,200,'PUT')
assert.equal((await req('clients/me',user)).id,customer.id)
const car=cars[0]
const f={startDate:date(0),endDate:date(2),vehicleId:car.id}
const available=()=>req('availability?startDate='+f.startDate+'&endDate='+f.endDate,user)
assert.ok((await available()).includes(car.id))
const b=await req('reservations',user,f,201)
assert.ok(!(await available()).includes(car.id))
await req('reservations',agent,{...f,clientId:customer.id},409)
await req('reservations/'+b.id,other,null,404,'DELETE')
assert.equal((await req('reservations',other)).length,0)
console.log('Réservations, propriété et conflits OK')
const km=(await req('vehicles',agent)).find(x=>x.id===car.id).km
const start={reservationId:b.id,km,fuel:100,deposit:1000}
await req('contracts',agent,{...start,km:km-1},409)
assert.equal((await req('reservations/'+b.id,user)).status,'CONFIRMED')
const contract=await req('contracts',agent,start,201)
assert.equal(contract.status,'ACTIVE')
const returned=await req('contracts/'+contract.id+'/return',agent,{km:km+100,fuel:100,damageFee:10,fuelFee:0,conditionNote:'Test'})
assert.equal(returned.status,'CLOSED')
assert.equal(returned.total,2*car.price+10)
const pay={contractId:contract.id,requestId:randomUUID(),method:'CASH',amount:100}
const first=await req('payments',agent,pay,201)
assert.equal((await req('payments',agent,pay,201)).id,first.id)
await req('payments',agent,{...pay,requestId:randomUUID(),amount:returned.total},422)
await req('payments',agent,{...pay,requestId:randomUUID(),amount:returned.total-100},201)
assert.equal((await req('payments/contract/'+contract.id+'/balance',agent)).remaining,0)
assert.equal((await req('contracts',agent)).find(x=>x.id===contract.id).status,'PAID')
await req('users/'+agentUser.id,admin,null,204,'DELETE')
await req('contracts',agent,null,401)
await req('auth/password',admin,{current:password,password:password},204,'PUT')
await req('users',admin,null,401)
console.log('Compensation, retour, solde, idempotence et révocation OK')
