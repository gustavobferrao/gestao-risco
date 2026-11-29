export function tempoAtras(minutos) {
  if (minutos < 60) return `há ${minutos} min`
  const horas = Math.floor(minutos / 60)
  if (horas < 24) return `há ${horas} h`
  const dias = Math.floor(horas / 24)
  return dias === 1 ? 'há 1 dia' : `há ${dias} dias`
}

/** Distância de um abrigo até o centro da cidade (o SafeZone não usa o GPS). */
export function kmDoCentro(km) {
  return `${km.toString().replace('.', ',')} km do centro`
}

/** Distância do abrigo até a área do alerta da cidade, ou até o centro quando não há alerta. */
export function distanciaAbrigo(abrigo) {
  if (!abrigo.referencia) return kmDoCentro(abrigo.distanciaKm)
  return `${abrigo.distanciaKm.toString().replace('.', ',')} km de ${abrigo.referencia}`
}

export function formatarDistancia(metros) {
  if (metros < 1000) return `${metros} m`
  return `${(metros / 1000).toString().replace('.', ',')} km`
}
