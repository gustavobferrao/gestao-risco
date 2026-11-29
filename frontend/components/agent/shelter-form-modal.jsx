'use client'

import { useState } from 'react'
import { MapPin, Save } from 'lucide-react'
import { Modal } from '@/components/agent/modal'
import { TextField } from '@/components/agent/fields'
import { abrigosService } from '@/lib/api/services'
import { maskTelefone, onlyDigits } from '@/lib/masks'

/**
 * Confirma um candidato (escola, faculdade, ginásio) como abrigo ou atualiza um abrigo ativo.
 * Nome e endereço vêm da fonte (OpenStreetMap) e não mudam aqui.
 */
export function ShelterFormModal({ abrigo, onSalvo, onFechar }) {
  const confirmando = abrigo.situacao === 'CANDIDATO'
  const [capacidade, setCapacidade] = useState(abrigo.capacidade != null ? String(abrigo.capacidade) : '')
  const [vagas, setVagas] = useState(abrigo.vagas_disponiveis != null ? String(abrigo.vagas_disponiveis) : '')
  const [telefone, setTelefone] = useState(abrigo.telefone ? maskTelefone(abrigo.telefone) : '')
  const [tentou, setTentou] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [erroApi, setErroApi] = useState('')

  const cap = Number(capacidade)
  const vag = Number(vagas)
  const digitosTelefone = onlyDigits(telefone).length

  const erros = {
    capacidade: capacidade === '' || !Number.isInteger(cap) || cap < 1 ? 'Informe quantas pessoas o local acolhe.' : undefined,
    vagas:
      vagas === '' || !Number.isInteger(vag) || vag < 0
        ? 'Informe quantas vagas estão livres agora.'
        : cap >= 1 && vag > cap
          ? 'As vagas não podem ser maiores que a capacidade.'
          : undefined,
    telefone: digitosTelefone < 10 || digitosTelefone > 15 ? 'Informe o telefone com DDD.' : undefined,
  }
  const temErro = Object.values(erros).some(Boolean)

  const enviar = async (e) => {
    e.preventDefault()
    if (temErro) {
      setTentou(true)
      return
    }
    setEnviando(true)
    setErroApi('')
    try {
      const salvo = await abrigosService.salvarOperacao(abrigo.id, { capacidade: cap, vagas: vag, telefone })
      onSalvo(salvo, confirmando)
    } catch (erro) {
      setErroApi(erro.message ?? 'Não foi possível salvar. Tente novamente.')
      setEnviando(false)
    }
  }

  const mostrar = (campo) => (tentou ? erros[campo] : undefined)

  return (
    <Modal
      titulo={confirmando ? 'Confirmar como abrigo' : 'Atualizar abrigo'}
      descricao={
        confirmando
          ? 'Confirme só depois de combinar com a direção do local. Depois de confirmado, ele aparece para os moradores.'
          : undefined
      }
      onFechar={onFechar}
    >
      <form onSubmit={enviar} noValidate className="flex flex-col gap-4">
        <div className="rounded-xl bg-bg p-3">
          <p className="text-lg font-extrabold">{abrigo.nome}</p>
          <p className="mt-1 flex items-start gap-1.5 text-base text-ink2">
            <MapPin className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            {abrigo.endereco}
          </p>
        </div>
        <div className="grid grid-cols-2 gap-3">
          <TextField
            id="abrigo-capacidade"
            label="Capacidade total"
            inputMode="numeric"
            value={capacidade}
            onChange={(e) => setCapacidade(e.target.value.replace(/\D/g, ''))}
            error={mostrar('capacidade')}
          />
          <TextField
            id="abrigo-vagas"
            label="Vagas disponíveis"
            inputMode="numeric"
            value={vagas}
            onChange={(e) => setVagas(e.target.value.replace(/\D/g, ''))}
            error={mostrar('vagas')}
          />
        </div>
        <TextField
          id="abrigo-telefone"
          label="Telefone do local"
          type="tel"
          inputMode="tel"
          placeholder="(24) 2222-0000"
          value={telefone}
          onChange={(e) => setTelefone(maskTelefone(e.target.value))}
          error={mostrar('telefone')}
        />

        {erroApi && (
          <p role="alert" className="text-base font-semibold text-crit-ink">
            {erroApi}
          </p>
        )}

        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <button
            type="button"
            onClick={onFechar}
            className="min-h-12 rounded-xl border-2 border-line-strong px-5 text-base font-bold hover:bg-brand-soft"
          >
            Cancelar
          </button>
          <button
            type="submit"
            disabled={enviando}
            className="flex min-h-12 items-center justify-center gap-2 rounded-xl bg-brand px-5 text-base font-extrabold text-brand-fg disabled:opacity-60"
          >
            <Save className="size-5" aria-hidden="true" />
            {enviando ? 'Salvando…' : confirmando ? 'Confirmar abrigo' : 'Salvar alterações'}
          </button>
        </div>
      </form>
    </Modal>
  )
}
