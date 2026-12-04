import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api/client'
import type { GenderFilter, ProgramSummary } from '../api/client'
import { FilterSelect } from '../components/search/FilterSelect'
import { LoadingButton } from '../components/ui/LoadingButton'
import { Snackbar } from '../components/ui/Snackbar'
import { parseApiErrorMessage } from '../utils/attendance'
import {
  programGenderLabel,
  programGenderOptions,
  seasonOfDate,
  seasonMonths,
  seasonOptions,
  toProgramGender,
} from '../utils/programs'
import { currentAcademicYear, formatIsoDate, formatPeriod } from '../utils/search'

type ProgramDraft = {
  name: string
  programDate: string
  gender: GenderFilter | ''
}

function draftFrom(program: ProgramSummary): ProgramDraft {
  return {
    name: program.name,
    programDate: program.programDate ?? '',
    gender: program.gender ?? '',
  }
}

function draftsEqual(left: ProgramDraft, right: ProgramDraft): boolean {
  return left.name === right.name && left.programDate === right.programDate && left.gender === right.gender
}

export function EducationsPage() {
  const [season, setSeason] = useState(String(currentAcademicYear()))
  const [newName, setNewName] = useState('')
  const [newDate, setNewDate] = useState('')
  const [newGender, setNewGender] = useState<GenderFilter | ''>('')
  const [drafts, setDrafts] = useState<Record<number, ProgramDraft>>({})
  const [message, setMessage] = useState<{ type: 'success' | 'error'; text: string } | null>(null)
  const queryClient = useQueryClient()
  const academicYear = Number(season)

  const programsQuery = useQuery({
    queryKey: ['season-programs', academicYear],
    queryFn: () => api.seasonPrograms(academicYear),
  })

  const healthQuery = useQuery({ queryKey: ['health'], queryFn: api.health })

  useEffect(() => {
    setDrafts(Object.fromEntries((programsQuery.data ?? []).map((program) => [program.id, draftFrom(program)])))
  }, [programsQuery.data])

  const byMonth = useMemo(() => {
    const groups = new Map<string, ProgramSummary[]>()
    for (const program of programsQuery.data ?? []) {
      const key = `${program.year}-${program.month}`
      groups.set(key, [...(groups.get(key) ?? []), program])
    }
    return groups
  }, [programsQuery.data])

  function invalidatePrograms() {
    void queryClient.invalidateQueries({ queryKey: ['season-programs'] })
    void queryClient.invalidateQueries({ queryKey: ['programs'] })
    void queryClient.invalidateQueries({ queryKey: ['attendance'] })
  }

  function errorText(error: unknown, fallback: string) {
    return error instanceof Error ? parseApiErrorMessage(error.message) : fallback
  }

  const createMutation = useMutation({
    mutationFn: api.createProgram,
    onSuccess: (created) => {
      setNewName('')
      setNewDate('')
      setNewGender('')
      const createdSeason = created.programDate ? seasonOfDate(created.programDate) : academicYear
      setSeason(String(createdSeason))
      setMessage({ type: 'success', text: 'Eğitim eklendi.' })
      invalidatePrograms()
    },
    onError: (error) => setMessage({ type: 'error', text: errorText(error, 'Eğitim eklenemedi.') }),
  })

  const updateMutation = useMutation({
    mutationFn: (input: { id: number; draft: ProgramDraft }) =>
      api.updateProgram(input.id, {
        name: input.draft.name.trim(),
        programDate: input.draft.programDate,
        gender: toProgramGender(input.draft.gender),
      }),
    onSuccess: () => {
      setMessage({ type: 'success', text: 'Eğitim güncellendi.' })
      invalidatePrograms()
    },
    onError: (error) => setMessage({ type: 'error', text: errorText(error, 'Eğitim güncellenemedi.') }),
  })

  function validate(draft: ProgramDraft): string | null {
    if (!draft.name.trim()) return 'Eğitim adı zorunlu.'
    if (!draft.programDate) return 'Tarih zorunlu.'
    return null
  }

  function handleCreate(event: FormEvent) {
    event.preventDefault()
    const draft = { name: newName, programDate: newDate, gender: newGender }
    const error = validate(draft)
    if (error) {
      setMessage({ type: 'error', text: error })
      return
    }
    createMutation.mutate({ name: newName.trim(), programDate: newDate, gender: toProgramGender(newGender) })
  }

  function handleUpdate(event: FormEvent, program: ProgramSummary) {
    event.preventDefault()
    const draft = drafts[program.id] ?? draftFrom(program)
    const error = validate(draft)
    if (error) {
      setMessage({ type: 'error', text: error })
      return
    }
    updateMutation.mutate({ id: program.id, draft })
  }

  const totalPrograms = programsQuery.data?.length ?? 0

  return (
    <div className="page-stack">
      <section className="panel">
        <h2>Eğitimler</h2>
        <p className="panel-subtitle">
          Sezondaki eğitimleri ay ay görün, yeni eğitim ekleyin. Kızlara veya erkeklere ayrı yapılan eğitimlerde
          katılım listesine yalnızca o bursiyerler gelir. Cinsiyeti adından anlaşılamayanlar her iki listede de
          görünür.
        </p>

        <form className="program-add-form" onSubmit={handleCreate}>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="education-name">
              Eğitim adı
            </label>
            <input
              id="education-name"
              className="program-field"
              value={newName}
              maxLength={255}
              onChange={(event) => setNewName(event.target.value)}
              placeholder="Örn. Eğitimci-Yazar söyleşisi"
            />
          </div>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="education-date">
              Tarih
            </label>
            <input
              id="education-date"
              className="program-field"
              type="date"
              value={newDate}
              onChange={(event) => setNewDate(event.target.value)}
            />
          </div>
          <div className="filter-select">
            <label className="filter-select__label" htmlFor="education-gender">
              Katılımcılar
            </label>
            <select
              id="education-gender"
              className="program-field"
              value={newGender}
              onChange={(event) => setNewGender(event.target.value as GenderFilter | '')}
            >
              {programGenderOptions.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>
          <LoadingButton type="submit" loading={createMutation.isPending}>
            Eğitim ekle
          </LoadingButton>
        </form>

        <div className="filter-toolbar">
          <FilterSelect
            label="Sezon"
            value={season}
            onChange={(value) => {
              setSeason(value)
              setMessage(null)
            }}
            options={seasonOptions(currentAcademicYear())}
          />
        </div>

        {programsQuery.isLoading && <p>Eğitimler yükleniyor…</p>}
        {programsQuery.error && <p className="error">Eğitim listesi alınamadı.</p>}
        {programsQuery.data && totalPrograms === 0 && <p>Bu sezon için henüz eğitim eklenmemiş.</p>}

        {programsQuery.data && totalPrograms > 0 && (
          <div className="education-season">
            {seasonMonths(academicYear).map(({ year, month }) => {
              const programs = byMonth.get(`${year}-${month}`) ?? []
              return (
                <div key={`${year}-${month}`} className="program-event-list">
                  <h3>{formatPeriod(year, month)}</h3>
                  {programs.length === 0 && <p className="education-empty">Bu ay eğitim yok.</p>}
                  {programs.map((program) => {
                    const draft = drafts[program.id] ?? draftFrom(program)
                    const unchanged = draftsEqual(draft, draftFrom(program))
                    const updating = updateMutation.isPending && updateMutation.variables?.id === program.id
                    const setDraft = (patch: Partial<ProgramDraft>) =>
                      setDrafts((current) => ({ ...current, [program.id]: { ...draft, ...patch } }))
                    return (
                      <form
                        key={program.id}
                        className="program-event-row"
                        onSubmit={(event) => handleUpdate(event, program)}
                      >
                        <input
                          className="program-field"
                          type="text"
                          aria-label={`${program.name} adı`}
                          value={draft.name}
                          maxLength={255}
                          onChange={(event) => setDraft({ name: event.target.value })}
                        />
                        <input
                          className="program-field"
                          type="date"
                          aria-label={`${program.name} tarihi`}
                          value={draft.programDate}
                          onChange={(event) => setDraft({ programDate: event.target.value })}
                        />
                        <select
                          className="program-field"
                          aria-label={`${program.name} katılımcıları`}
                          value={draft.gender}
                          onChange={(event) => setDraft({ gender: event.target.value as GenderFilter | '' })}
                        >
                          {programGenderOptions.map((option) => (
                            <option key={option.value} value={option.value}>
                              {option.label}
                            </option>
                          ))}
                        </select>
                        <button type="submit" className="btn-secondary" disabled={unchanged || updating}>
                          {updating ? 'Kaydediliyor…' : 'Güncelle'}
                        </button>
                        <span
                          className="badge badge--muted"
                          title={`${formatIsoDate(program.programDate)} · ${programGenderLabel(program.gender)}`}
                        >
                          {program.attendedCount} / {program.totalCount} katıldı
                        </span>
                        <Link
                          className="btn-secondary"
                          to={`/program-katilim?yil=${program.year}&ay=${program.month}&program=${program.id}`}
                        >
                          Katılım listesi →
                        </Link>
                      </form>
                    )
                  })}
                </div>
              )
            })}
          </div>
        )}
      </section>

      <section className="panel">
        <h3>Sistem</h3>
        {healthQuery.isLoading && <p>Backend bağlantısı kontrol ediliyor…</p>}
        {healthQuery.error && (
          <p className="error">Backend bağlantısı kurulamadı. PostgreSQL ve backend servisini başlatın.</p>
        )}
        {healthQuery.data && (
          <ul className="info-list">
            <li>
              <strong>Durum:</strong> {healthQuery.data.status}
            </li>
            <li>
              <strong>Mülakat eşiği:</strong> {healthQuery.data.interviewPassThreshold} / 105
            </li>
            <li>
              <strong>Komite üye sayısı:</strong> {healthQuery.data.committeeMemberCount}
            </li>
            <li>
              <strong>Mülakat gelir eşiği:</strong>{' '}
              {healthQuery.data.familyIncomeInterviewMax.toLocaleString('tr-TR')} TL
            </li>
          </ul>
        )}
      </section>

      {message && <Snackbar message={message.text} severity={message.type} onClose={() => setMessage(null)} />}
    </div>
  )
}
