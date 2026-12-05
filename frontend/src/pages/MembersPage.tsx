import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useMemo, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { MemberSummary } from '../api/client'
import { FilterSelect } from '../components/search/FilterSelect'
import { TableSearchBar } from '../components/search/TableSearchBar'
import { LoadingButton } from '../components/ui/LoadingButton'
import { Snackbar } from '../components/ui/Snackbar'
import { useDebouncedValue } from '../hooks/useDebouncedValue'
import { parseApiErrorMessage } from '../utils/attendance'
import { currentYearMonth, formatMoney, formatYearMonth, parseMoneyInput } from '../utils/members'
import { matchesQuery } from '../utils/search'

type Draft = {
  fullName: string
  pledgedScholarships: string
  monthlyDues: string
  followUpBy: string
  accrualStart: string
}

const emptyDraft = (): Draft => ({
  fullName: '',
  pledgedScholarships: '',
  monthlyDues: '',
  followUpBy: '',
  accrualStart: currentYearMonth(),
})

function errorText(error: unknown, fallback: string) {
  return error instanceof Error ? parseApiErrorMessage(error.message) : fallback
}

export function MembersPage() {
  const queryClient = useQueryClient()
  const [search, setSearch] = useState('')
  const [followUpFilter, setFollowUpFilter] = useState('')
  const [onlyDebt, setOnlyDebt] = useState(false)
  const [showForm, setShowForm] = useState(false)
  const [draft, setDraft] = useState<Draft>(emptyDraft)
  const [message, setMessage] = useState<{ type: 'success' | 'error'; text: string } | null>(null)
  const debouncedSearch = useDebouncedValue(search)

  const membersQuery = useQuery({ queryKey: ['members'], queryFn: api.members })
  const members = useMemo(() => membersQuery.data ?? [], [membersQuery.data])

  const followUpOptions = useMemo(() => {
    const names = Array.from(new Set(members.map((m) => m.followUpBy).filter((v): v is string => !!v))).sort((a, b) =>
      a.localeCompare(b, 'tr'),
    )
    return [{ value: '', label: 'Tümü' }, ...names.map((name) => ({ value: name, label: name }))]
  }, [members])

  const filtered = useMemo(
    () =>
      members.filter(
        (m) =>
          matchesQuery(debouncedSearch, m.fullName, m.followUpBy) &&
          (!followUpFilter || m.followUpBy === followUpFilter) &&
          (!onlyDebt || m.balance > 0),
      ),
    [members, debouncedSearch, followUpFilter, onlyDebt],
  )

  const totals = useMemo(() => {
    const active = filtered.filter((m) => m.active)
    return {
      pledged: active.reduce((sum, m) => sum + m.pledgedScholarships, 0),
      monthlyScholarship: active.reduce((sum, m) => sum + m.monthlyScholarship, 0),
      monthlyDues: active.reduce((sum, m) => sum + m.monthlyDues, 0),
      accrued: filtered.reduce((sum, m) => sum + m.totalAccrued, 0),
      collected: filtered.reduce((sum, m) => sum + m.totalCollected, 0),
      balance: filtered.reduce((sum, m) => sum + m.balance, 0),
    }
  }, [filtered])

  function refresh() {
    void queryClient.invalidateQueries({ queryKey: ['members'] })
    void queryClient.invalidateQueries({ queryKey: ['member'] })
    void queryClient.invalidateQueries({ queryKey: ['member-transactions'] })
  }

  const createMutation = useMutation({
    mutationFn: api.createMember,
    onSuccess: (created: MemberSummary) => {
      setDraft(emptyDraft())
      setShowForm(false)
      setMessage({ type: 'success', text: `${created.fullName} eklendi, tahakkukları oluşturuldu.` })
      refresh()
    },
    onError: (error) => setMessage({ type: 'error', text: errorText(error, 'Bağışçı eklenemedi.') }),
  })

  function handleCreate(event: FormEvent) {
    event.preventDefault()
    const name = draft.fullName.trim()
    const pledged = draft.pledgedScholarships.trim() === '' ? 0 : Number(draft.pledgedScholarships)
    const dues = draft.monthlyDues.trim() === '' ? 0 : parseMoneyInput(draft.monthlyDues)
    if (!name) return setMessage({ type: 'error', text: 'Ad soyad zorunlu.' })
    if (!Number.isInteger(pledged) || pledged < 0) return setMessage({ type: 'error', text: 'Burs adedi geçersiz.' })
    if (dues == null) return setMessage({ type: 'error', text: 'Aylık aidat geçersiz.' })
    if (!draft.accrualStart) return setMessage({ type: 'error', text: 'Başlangıç ayı zorunlu.' })
    createMutation.mutate({
      fullName: name,
      pledgedScholarships: pledged,
      monthlyDues: dues,
      followUpBy: draft.followUpBy.trim() || null,
      accrualStart: draft.accrualStart,
      active: true,
      note: null,
    })
  }

  return (
    <div className="page-stack">
      <section className="panel">
        <h2>Bağışçı Cari</h2>
        <p className="panel-subtitle">
          Bağışçıları bir kez elle girin. Taahhüt edilen burs adedi her ay (Ekim–Haziran, sezonun 9 ayı) aylık burs
          tutarı olarak cariye tahakkuk eder ve bakiyeye eklenir. Aylık aidat da her ay otomatik yazılır. Ödeme
          geldikçe kişinin detayından tahsilat girin; bakiyeden düşer. İhtiyaç anında o kişinin cari dökümünü Excel
          olarak alın.
        </p>

        <div className="prescreen-stats member-stats">
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{totals.pledged}</span>
            <span className="prescreen-stat__label">Taahhüt edilen burs</span>
          </div>
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{formatMoney(totals.monthlyScholarship)}</span>
            <span className="prescreen-stat__label">Aylık burs</span>
          </div>
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{formatMoney(totals.monthlyDues)}</span>
            <span className="prescreen-stat__label">Aylık aidat</span>
          </div>
          <div className="prescreen-stat">
            <span className="prescreen-stat__value">{formatMoney(totals.collected)}</span>
            <span className="prescreen-stat__label">Toplam tahsilat</span>
          </div>
          <div className="prescreen-stat member-stat--balance">
            <span className="prescreen-stat__value">{formatMoney(totals.balance)}</span>
            <span className="prescreen-stat__label">Toplam bakiye (alacak)</span>
          </div>
        </div>

        <div className="member-actions">
          <button type="button" className="btn-secondary" onClick={() => setShowForm((v) => !v)}>
            {showForm ? 'Formu kapat' : '+ Bağışçı ekle'}
          </button>
          <button type="button" className="btn-secondary" onClick={() => void api.exportMembers()}>
            Listeyi Excel'e aktar
          </button>
        </div>

        {showForm && (
          <form className="program-add-form" onSubmit={handleCreate}>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="member-name">Ad soyad</label>
              <input id="member-name" className="program-field" maxLength={255} value={draft.fullName}
                onChange={(e) => setDraft({ ...draft, fullName: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="member-pledged">Burs adedi</label>
              <input id="member-pledged" className="program-field" inputMode="numeric" value={draft.pledgedScholarships}
                onChange={(e) => setDraft({ ...draft, pledgedScholarships: e.target.value })} placeholder="0" />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="member-dues">Aylık aidat (TL)</label>
              <input id="member-dues" className="program-field" inputMode="decimal" value={draft.monthlyDues}
                onChange={(e) => setDraft({ ...draft, monthlyDues: e.target.value })} placeholder="0" />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="member-follow">Kim arasın</label>
              <input id="member-follow" className="program-field" maxLength={100} value={draft.followUpBy}
                onChange={(e) => setDraft({ ...draft, followUpBy: e.target.value })} />
            </div>
            <div className="filter-select">
              <label className="filter-select__label" htmlFor="member-start">Tahakkuk başlangıcı</label>
              <input id="member-start" className="program-field" type="month" value={draft.accrualStart}
                onChange={(e) => setDraft({ ...draft, accrualStart: e.target.value })} />
            </div>
            <LoadingButton type="submit" loading={createMutation.isPending}>Kaydet</LoadingButton>
          </form>
        )}

        <div className="filter-toolbar">
          <FilterSelect label="Kim arasın" value={followUpFilter} onChange={setFollowUpFilter} options={followUpOptions} />
          <FilterSelect
            label="Bakiye"
            value={onlyDebt ? 'borclu' : ''}
            onChange={(value) => setOnlyDebt(value === 'borclu')}
            options={[
              { value: '', label: 'Tümü' },
              { value: 'borclu', label: 'Yalnızca bakiyesi olanlar' },
            ]}
          />
        </div>
        <div className="toolbar">
          <TableSearchBar value={search} onChange={setSearch} placeholder="Bağışçı veya takip eden ara…"
            resultCount={filtered.length} />
        </div>

        {membersQuery.isLoading && <p>Yükleniyor…</p>}
        {membersQuery.error && <p className="error">Bağışçı listesi alınamadı.</p>}
        {membersQuery.data && members.length === 0 && (
          <p>Henüz bağışçı yok. Yukarıdan bir kez ekleyin; sonraki ayların tahakkuku kendiliğinden işlenir.</p>
        )}

        {filtered.length > 0 && (
          <div className="table-scroll">
            <table className="data-table data-table--nowrap">
              <thead>
                <tr>
                  <th>Bağışçı</th>
                  <th className="num">Burs adedi</th>
                  <th className="num">Aylık burs</th>
                  <th className="num">Aylık aidat</th>
                  <th>Kim arasın</th>
                  <th>Başlangıç</th>
                  <th className="num">Tahakkuk</th>
                  <th className="num">Tahsilat</th>
                  <th className="num">Bakiye</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {filtered.map((m) => (
                  <tr key={m.id} className={m.active ? '' : 'row-muted'}>
                    <td>
                      <Link to={`/cari/${m.id}`}>{m.fullName}</Link>
                      {!m.active && <span className="badge badge--muted"> Pasif</span>}
                    </td>
                    <td className="num">{m.pledgedScholarships}</td>
                    <td className="num">{formatMoney(m.monthlyScholarship)}</td>
                    <td className="num">{formatMoney(m.monthlyDues)}</td>
                    <td>{m.followUpBy ?? '—'}</td>
                    <td>{formatYearMonth(m.accrualStart)}</td>
                    <td className="num">{formatMoney(m.totalAccrued)}</td>
                    <td className="num">{formatMoney(m.totalCollected)}</td>
                    <td className="num">
                      <span className={`badge ${m.balance > 0 ? 'badge--danger' : 'badge--success'}`}>
                        {formatMoney(m.balance)}
                      </span>
                    </td>
                    <td>
                      <Link className="btn-secondary" to={`/cari/${m.id}`}>Cari →</Link>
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
