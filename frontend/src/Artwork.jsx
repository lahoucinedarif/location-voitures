import React from 'react'

const models = new Set([
  'dacia-sandero', 'renault-clio', 'dacia-duster',
  'peugeot-208', 'hyundai-tucson', 'toyota-corolla'
])

export function Car({brand,model,hero=false}) {
  const label = `${brand} ${model}`
  const key = label.trim().toLowerCase().replace(/[\s-]+/g,'-')
  if (!models.has(key)) return <span className="missing-photo">{label}</span>
  return <img className="car" src={`/voitures/${key}.jpg`} alt={label}
    loading={hero?'eager':'lazy'} fetchPriority={hero?'high':'auto'}/>
}
