import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router-dom'
import { api } from '../api/client'
import type { MemberSummary } from '../api/client'
import { LoadingButton } from '../components/ui/LoadingButton'
import { Snackbar } from '../components/ui/Snackbar'
import { parseApiErrorMessage } from '../utils/attendance'
import { formatMoney, formatYearMonth, parseMoneyInput, todayIso } from '../utils/members'
import { formatIsoDate } from '../utils/search'

type EditDraft = {
  fullName: string
  pledgedScholarships: string
  monthlyDues: string
  followUpBy: string
  accrualStart: string
  active: boolean
  note: string
}

function editDraftFrom(member: MemberSummary): EditDraft {
  return {
    fullName: member.fullName,
    pledgedScholarships: String(member.pledgedScholarships),
    monthlyDues: String(member.monthlyDues),
    followUpBy: member.followUpBy ?? '',
    accrualStart: member.accrualStart,
    active: member.active,
    note: member.note ?? '',
  }
}

function errorText(error: unknown, fallback: string) {
  return error instanceof Error ? parseApiErrorMessage(error.message) : fallback
}

export function MemberDetailPage() {
  const { id } = useParams()
  const memberId = Number(id)
  const queryClient = useQueryClient()
  const [collectionDate, setCollectionDate] = useState(todayIso())
  const [collectionAmount, setCollectionAmount] = useState('')
  const [collectionKind, setCollectionKind] = useState<'AIDAT' | 'BURS'>('AIDAT')
  const [collectionNote, setCollectionNote] = useState('')
  const [edit, setEdit] = useState<EditDraft | null>(null)
  const [message, setMessage] = useState<{ type: 'success' | 'error'; text: string } | null>(null)

  const memberQuery = useQuery({
    queryKey: ['member', memberId],
    queryFn: () => api.member(memberId),
    enabled: Number.isFinite(memberId),
  })
  const ledgerQuery = useQuery({
    queryKey: ['member-transactions', memberId],
    queryFn: () => api.memberTransactions(memberId),
    enabled: Number.isFinite(memberId),
  })

  function refresh() {
    void queryClient.invalidateQueries({ queryKey: ['members'] })
    void queryClient.invalidateQueries({ queryKey: ['member', memberId] })
    void queryClient.invalidateQueries({ queryKey: ['member-transactions', memberId] })
  }

  const collectionMutation = useMutation({
    mutationFn: (body: { transactionDate: string; amount: number; description: string | null; kind: 'AIDAT' | 'BURS' }) =>
      api.addMemberCollection(memberId, body),
    onSuccess: (_data, body) => {
      setCollectionAmount('')
      setCollectionNote('')
      setMessage({
        type: 'success',
        text: body.kind === 'BURS'
          ? 'Burs tahsilatı kaydedildi, yıllık burs toplamından ve genel toplamdan düşüldü.'
          : 'Aidat tahsilatı kaydedildi, yıllık aidat toplamından ve genel toplamdan düşüldü.',
      })
      refresh()
    },
    onError: (error) => setMessage({ type: 'error', text: errorText(error, 'Tahsilat kaydedilemedi.') }),
  })

  const deleteMutation = useMutation({
    mutationFn: api.deleteMemberCollection,
    onSuccess: () => {
      setMessage({ type: 'success', text: 'Tahsilat silindi.' })
      refresh()
    },
    onError: (error) => setMessage({ type: 'error', text: errorText(error, 'Tahsilat silinemedi.') }),
  })

  const updateMutation = useMutation({
    mutationFn: (draft: EditDraft) =>
      api.updateMember(memberId, {
        fullName: draft.fullName.trim(),
        pledgedScholarships: Number(draft.pledgedScholarships || 0),
        monthlyDues: parseMoneyInput(draft.monthlyDues || '0') ?? 0,
        followUpBy: draft.followUpBy.trim() || null,
        accrualStart: draft.accrualStart,
        active: draft.active,
        note: draft.note.trim() || null,
      }),
    onSuccess: () => {
      setEdit(null)
      setMessage({ type: 'success', text: 'Bağışçı bilgileri güncellendi.' })
      refresh()
    },
    onError: (error) => setMessage({ type: 'error', text: errorText(error, 'Güncellenemedi.') }),
  })

  function handleCollection(event: FormEvent) {
    event.preventDefault()
    const amount = parseMoneyInput(collectionAmount)
    if (amount == null || amount <= 0) {
      setMessage({ type: 'error', text: 'Geçerli bir tahsilat tutarı girin (örn. 7500 veya 7.500,50).' })
      return
    }
    if (!collectionDate) {
      setMessage({ type: 'error', text: 'Tahsilat tarihi zorunlu.' })
      return
    }
    collectionMutation.mutate({
      transactionDate: collectionDate,
      amount,
      description: collectionNote.trim() || null,
      kind: collectionKind,
    })
  }

  function handleUpdate(event: FormEvent) {
    event.preventDefault()
    if (!edit) return
    const pledged = Number(edit.pledgedScholarships || 0)
    if (!edit.fullName.trim()) return setMessage({ type: 'error', text: 'Ad soyad zorunlu.' })
    if (!Number.isInteger(pledged) || pledged < 0) return setMessage({ type: 'error', text: 'Burs adedi geçersiz.' })
    if (parseMoneyInput(edit.monthlyDues || '0') == null) {
      return setMessage({ type: 'error', text: 'Aylık aidat geçersiz.' })
    }
    updateMutation.mutate(edit)
  }

  const member = memberQuery.data
  const rows = ledgerQuery.data ?? []

  if (memberQuery.isLoading) return <section className="panel"><p>Yükleniyor…</p></section>
  if (memberQuery.error || !member) {
    return (
      <section className="panel">
        <p className="error">Bağışçı bulunamadı.</p>
        <Link to="/cari">← Bağışçı listesine dön</Link>
      </section>
    )
  }

  return (
    <div className="page-stack">
      <section className="panel">
        <p><Link to="/cari">← Bağışçı listesi</Link></p>
        <div className="member-ledger-head">
          <div>
            <h2>{member.fullName} {!member.active && <span className="badge badge--muted">Pasif</span>}</h2>
            <p className="panel-subtitle">
              {member.pledgedScholarships} burs × {formatMoney(member.scholarshipUnit)} × 10 ay = yıllık burs{' '}
              {formatMoney(member.annualScholarship)} · Aylık aidat {formatMoney(member.monthlyDues)} × 12 = yıllık aidat{' '}
              {formatMoney(member.annualDues)} · Kim arasın: {member.followUpBy ?? '—'} · Başlangıç:{' '}
              {formatYearMonth(member.accrualStart)}
            </p>
          </div>
          <div className="member-actions">
            <button type="button" className="btn-secondary" onClick={() => setEdit(edit ? null : editDraftFrom(member))}>
              {edit ? 'Düzenlemeyi kapat' : 'Bilgileri düzenle'}
            </button>
            <button type="button" className="btn-secondary" onClick={() => void api.exportMemberLedger(memberId)}>
              Cari dökümü Excel'e aktar
            </button>
          </div>
        </div>

        <div className="prescreen-stats member-stats">
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{formatMoney(member.annualScholarship)}</span>
            <span className="prescreen-stat__label">Yıllık burs toplamı</span>
          </div>
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{formatMoney(member.annualDues)}</span>
            <span className="prescreen-stat__label">Yıllık aidat toplamı</span>
          </div>
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{formatMoney(member.totalCollected)}</span>
            <span className="prescreen-stat__label">Toplam tahsilat</span>
          </div>
          <div className="prescreen-stat member-stat--balance">
            <span className="prescreen-stat__value">{formatMoney(member.grandTotal)}</span>
            <span className="prescreen-stat__label">Genel toplam</span>
          </div>
        </div>

        {edit && (
          <form className="program-add-form" onSubmit={handleUpdate}>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="edit-name">Ad soyad</label>
              <input id="edit-name" className="program-field" maxLength={255} value={edit.fullName}
                onChange={(e) => setEdit({ ...edit, fullName: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="edit-pledged">Burs adedi</label>
              <input id="edit-pledged" className="program-field" inputMode="numeric" value={edit.pledgedScholarships}
                onChange={(e) => setEdit({ ...edit, pledgedScholarships: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="edit-dues">Aylık aidat (TL)</label>
              <input id="edit-dues" className="program-field" inputMode="decimal" value={edit.monthlyDues}
                onChange={(e) => setEdit({ ...edit, monthlyDues: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="edit-follow">Kim arasın</label>
              <input id="edit-follow" className="program-field" maxLength={100} value={edit.followUpBy}
                onChange={(e) => setEdit({ ...edit, followUpBy: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="edit-start">Tahakkuk başlangıcı</label>
              <input id="edit-start" className="program-field" type="month" value={edit.accrualStart}
                onChange={(e) => setEdit({ ...edit, accrualStart: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="edit-active">Durum</label>
              <select id="edit-active" className="program-field" value={edit.active ? 'aktif' : 'pasif'}
                onChange={(e) => setEdit({ ...edit, active: e.target.value === 'aktif' })}>
                <option value="aktif">Aktif (tahakkuk devam)</option>
                <option value="pasif">Pasif (tahakkuk durur)</option>
              </select>
            </div>
            <LoadingButton type="submit" loading={updateMutation.isPending}>Kaydet</LoadingButton>
            <p className="panel-subtitle">
              Burs adedi veya aidat değişikliği yalnızca bundan sonraki aylara yansır; geçmiş tahakkuklar değişmez.
            </p>
          </form>
        )}
      </section>

      <section className="panel">
        <h3>Tahsilat gir</h3>
        <p className="panel-subtitle">
          Gelen tutarı yazın. Burs seçilirse yıllık burs toplamından, aidat seçilirse yıllık aidat toplamından düşer. Genel toplam ikisinin toplamıdır.
        </p>
        <form className="program-add-form" onSubmit={handleCollection}>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="col-date">Tarih</label>
            <input id="col-date" className="program-field" type="date" value={collectionDate}
              onChange={(e) => setCollectionDate(e.target.value)} />
          </div>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="col-kind">Ne için</label>
            <select id="col-kind" className="program-field" value={collectionKind}
              onChange={(e) => setCollectionKind(e.target.value as 'AIDAT' | 'BURS')}>
              <option value="AIDAT">Aidat</option>
              <option value="BURS">Burs</option>
            </select>
          </div>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="col-amount">Tutar (TL)</label>
            <input id="col-amount" className="program-field" inputMode="decimal" value={collectionAmount}
              onChange={(e) => setCollectionAmount(e.target.value)} placeholder="Örn. 7500" />
          </div>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="col-note">Açıklama</label>
            <input id="col-note" className="program-field" maxLength={500} value={collectionNote}
              onChange={(e) => setCollectionNote(e.target.value)} placeholder="Örn. Havale – Kasım aidatı" />
          </div>
          <LoadingButton type="submit" loading={collectionMutation.isPending}>Tahsilatı kaydet</LoadingButton>
        </form>
      </section>

      <section className="panel">
        <h3>Cari hareketleri</h3>
        {ledgerQuery.isLoading && <p>Yükleniyor…</p>}
        {ledgerQuery.error && <p className="error">Hareketler alınamadı.</p>}
        {ledgerQuery.data && rows.length === 0 && (
          <p>Henüz hareket yok. Tahakkuk, başlangıç ayı geldiğinde otomatik oluşur.</p>
        )}
        {rows.length > 0 && (
          <div className="table-scroll">
            <table className="data-table data-table--nowrap">
              <thead>
                <tr>
                  <th>Tarih</th>
                  <th>İşlem</th>
                  <th>Açıklama</th>
                  <th className="num">Borç</th>
                  <th className="num">Alacak</th>
                  <th className="num">Bakiye</th>
                  <th>Giren</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={row.id}>
                    <td>{formatIsoDate(row.transactionDate)}</td>
                    <td>
                      <span className={`badge ${row.type === 'TAHSILAT' ? 'badge--success' : 'badge--muted'}`}>
                        {row.typeLabel}
                      </span>
                    </td>
                    <td className="cell-clip" title={row.description ?? ''}>{row.description ?? '—'}</td>
                    <td className="num">{row.debit != null ? formatMoney(row.debit) : ''}</td>
                    <td className="num">{row.credit != null ? formatMoney(row.credit) : ''}</td>
                    <td className="num">{formatMoney(row.balance)}</td>
                    <td>{row.createdBy ?? '—'}</td>
                    <td>
                      {row.type !== 'BURS_TAHAKKUK' && row.type !== 'AIDAT_TAHAKKUK' && (
                        <button
                          type="button"
                          className="btn-secondary"
                          disabled={deleteMutation.isPending}
                          onClick={() => {
                            if (window.confirm(`${formatMoney(row.credit)} tutarındaki tahsilat silinsin mi?`)) {
                              deleteMutation.mutate(row.id)
                            }
                          }}
                        >
                          Sil
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {message && <Snackbar message={message.text} severity={message.type} onClose={() => setMessage(null)} />}
    </div>
  )
}
