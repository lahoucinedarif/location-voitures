import React from 'react'
import {day,days} from './forms'

// Calendar arithmetic in UTC avoids losing a day at a clock change.
function plusDays(start,count){
  const from=Date.parse(start)
  const to=from+count*86400000
  return Number.isInteger(count)&&count>0&&to<=Date.parse('9999-12-31')
    ?new Date(to).toISOString().slice(0,10):''
}

export function validRange({startDate,endDate}){
  return startDate>=day()&&days(startDate,endDate)>0
}

export default function RentalDates({range,onChange,disabled}){
  const {startDate,endDate}=range
  const count=days(startDate,endDate)
  const duration=count>0?count:0
  function resize(value){
    onChange({startDate,endDate:plusDays(startDate,value)})
  }
  function move(value){
    onChange({startDate:value,endDate:plusDays(value,duration||1)})
  }
  return <>
    <label>Départ<input type="date" required disabled={disabled} min={day()} value={startDate}
      onChange={e=>move(e.target.value)}/></label>
    <div className="length">Durée (jours)
      <div className="stepper">
        <button type="button" aria-label="Retirer un jour" disabled={disabled||duration<=1} onClick={()=>resize(duration-1)}>−</button>
        <input aria-label="Durée en jours" type="number" inputMode="numeric" min="1" step="1" required
          disabled={disabled||!startDate} value={duration||''} onFocus={e=>e.target.select()}
          onChange={e=>resize(Number(e.target.value))}/>
        <button type="button" aria-label="Ajouter un jour" disabled={disabled||!plusDays(startDate,duration+1)} onClick={()=>resize(duration+1)}>+</button>
      </div>
    </div>
    <label>Retour<input type="date" required disabled={disabled} min={plusDays(startDate,1)||day(1)}
      value={endDate} onChange={e=>onChange({startDate,endDate:e.target.value})}/></label>
  </>
}
