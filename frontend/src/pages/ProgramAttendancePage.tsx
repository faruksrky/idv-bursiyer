import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { api } from '../api/client'
import type { Attendance, AttendanceStatus, ExcuseStatus } from '../api/client'
import { ActiveFilterChip } from '../components/search/ActiveFilterChip'
import { ColumnFilterHeader, filterHeaderProps } from '../components/search/ColumnFilterHeader'
import { FilterChips } from '../components/search/FilterChips'
import { FilterSelect } from '../components/search/FilterSelect'
import { TableSearchBar } from '../components/search/TableSearchBar'
import { LoadingButton } from '../components/ui/LoadingButton'
import { Snackbar } from '../components/ui/Snackbar'
import { useColumnFilters } from '../hooks/useColumnFilters'
import { useDebouncedValue } from '../hooks/useDebouncedValue'
import {
  buildAttendanceUpdatePayload,
  buildMonthOptions,
  isPaymentEligible,
  needsExcuseText,
  parseApiErrorMessage,
  validateAttendanceDraft,
  type AttendanceDraft,
} from '../utils/attendance'
import { programGenderLabel } from '../utils/programs'
import { attendanceLabel, formatIsoDate, formatPeriod, matchesQuery, monthLabels } from '../utils/search'

const now = new Date()

const attendanceFilterOptions = [
  { value: '', label: 'Tümü' },
  { value: 'KATILDI', label: 'Katıldı' },
  { value: 'KATILMADI', label: 'Katılmadı' },
]

const excuseStatusOptions = [
  { value: 'YOK', label: 'Yok' },
  { value: 'KABUL', label: 'Kabul' },
  { value: 'RED', label: 'Red' },
]

function yearOptions(currentYear: number) {
  return [currentYear + 1, currentYear, currentYear - 1, currentYear - 2].map((year) => ({
    value: String(year),
    label: String(year),
  }))
}

function draftFromRow(row: Attendance): AttendanceDraft {
  return {
    attendanceStatus: row.attendanceStatus,
    excuseText: row.excuseText ?? '',
    excuseStatus: row.excuseStatus ?? 'YOK',
  }
}

function draftsEqual(left: AttendanceDraft, right: AttendanceDraft): boolean {
  return (
    left.attendanceStatus === right.attendanceStatus &&
    left.excuseText === right.excuseText &&
    left.excuseStatus === right.excuseStatus
  )
}

export function ProgramAttendancePage() {
  const currentYear = now.getFullYear()
  const [searchParams] = useSearchParams()
  const [year, setYear] = useState(searchParams.get('yil') ?? String(currentYear))
  const [month, setMonth] = useState(searchParams.get('ay') ?? String(now.getMonth() + 1))
  const [programFilter, setProgramFilter] = useState(searchParams.get('program') ?? '')
  const [search, setSearch] = useState('')
  const [attendanceFilter, setAttendanceFilter] = useState<AttendanceStatus | ''>('')
  const [drafts, setDrafts] = useState<Record<number, AttendanceDraft>>({})
  const [saveMessage, setSaveMessage] = useState<{ type: 'success' | 'error'; text: string } | null>(null)
  const debouncedSearch = useDebouncedValue(search)
  const queryClient = useQueryClient()

  const yearNumber = Number(year)
  const monthNumber = Number(month)
  const periodReady = Number.isFinite(yearNumber) && Number.isFinite(monthNumber)

  const programsQuery = useQuery({
    queryKey: ['programs', yearNumber, monthNumber],
    queryFn: () => api.programs(yearNumber, monthNumber),
    enabled: periodReady,
  })

  const { data, isLoading, error } = useQuery({
    queryKey: ['attendance', yearNumber, monthNumber],
    queryFn: () => api.attendance(yearNumber, monthNumber),
    enabled: periodReady,
  })

  const programs = useMemo(() => programsQuery.data ?? [], [programsQuery.data])
  const selectedProgram = programs.find((program) => String(program.id) === programFilter) ?? null

  // Ayda tek eğitim varsa onu seç; seçili eğitim bu ayda yoksa seçimi kaldır.
  useEffect(() => {
    if (!programsQuery.data) return
    if (programFilter && !programsQuery.data.some((program) => String(program.id) === programFilter)) {
      setProgramFilter('')
    } else if (!programFilter && programsQuery.data.length === 1) {
      const only = programsQuery.data[0]
      if (only) setProgramFilter(String(only.id))
    }
  }, [programsQuery.data, programFilter])

  useEffect(() => {
    if (!data) {
      setDrafts({})
      return
    }
    setDrafts(Object.fromEntries(data.map((row) => [row.id, draftFromRow(row)])))
  }, [data])

  const programRows = useMemo(
    () => (data ?? []).filter((row) => !programFilter || String(row.programId) === programFilter),
    [data, programFilter],
  )

  const attendanceColumns = useMemo(
    () => ({
      name: (row: Attendance) => row.scholarName,
      program: (row: Attendance) => row.programName,
      date: (row: Attendance) => formatIsoDate(row.programDate),
      attendance: (row: Attendance) =>
        attendanceLabel((drafts[row.id] ?? draftFromRow(row)).attendanceStatus),
      excuse: (row: Attendance) => (drafts[row.id] ?? draftFromRow(row)).excuseText,
      excuseStatus: (row: Attendance) => {
        const draft = drafts[row.id] ?? draftFromRow(row)
        return excuseStatusOptions.find((option) => option.value === draft.excuseStatus)?.label ?? draft.excuseStatus
      },
      payment: (row: Attendance) => {
        const draft = drafts[row.id] ?? draftFromRow(row)
        return isPaymentEligible(draft.attendanceStatus, draft.excuseStatus) ? 'Ödenir' : 'Ödenmez'
      },
    }),
    [drafts],
  )
  const columns = useColumnFilters(programRows, attendanceColumns)

  const filtered = useMemo(() => {
    return columns.filtered.filter((row) => {
      const draft = drafts[row.id] ?? draftFromRow(row)
      const matchesSearchQuery = matchesQuery(
        debouncedSearch,
        row.scholarName,
        row.programName,
        formatIsoDate(row.programDate),
      )
      const matchesAttendance =
        attendanceFilter === '' || draft.attendanceStatus === attendanceFilter
      return matchesSearchQuery && matchesAttendance
    })
  }, [columns.filtered, debouncedSearch, attendanceFilter, drafts])

  const changedRows = useMemo(() => {
    if (!data) return []
    return data.filter((row) => {
      const draft = drafts[row.id]
      if (!draft) return false
      return !draftsEqual(draft, draftFromRow(row))
    })
  }, [data, drafts])

  const attendanceMutation = useMutation({
    mutationFn: async (rows: Attendance[]) => {
      await Promise.all(
        rows.map((row) => {
          const draft = drafts[row.id]!
          return api.updateAttendance(row.id, buildAttendanceUpdatePayload(draft))
        }),
      )
      return rows.length
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['attendance', yearNumber, monthNumber] })
      void queryClient.invalidateQueries({ queryKey: ['season-programs'] })
      setSaveMessage({ type: 'success', text: 'Değişiklikler başarıyla kaydedildi.' })
    },
    onError: (mutationError) => {
      const message =
        mutationError instanceof Error
          ? parseApiErrorMessage(mutationError.message)
          : 'Kayıt sırasında hata oluştu.'
      setSaveMessage({ type: 'error', text: message })
    },
  })

  const canReset = search.length > 0 || attendanceFilter !== '' || columns.active
  const hasChanges = changedRows.length > 0
  const programOptions = [
    { value: '', label: programs.length > 1 ? 'Bu aydaki tüm eğitimler' : 'Tümü' },
    ...programs.map((program) => ({
      value: String(program.id),
      label: `${program.name} · ${formatIsoDate(program.programDate)} · ${programGenderLabel(program.gender)}`,
    })),
  ]

  function updateDraft(id: number, patch: Partial<AttendanceDraft>) {
    setDrafts((current) => {
      const previous = current[id]
      if (!previous) return current
      const next = { ...previous, ...patch }
      if (patch.attendanceStatus === 'KATILDI') {
        next.excuseText = ''
        next.excuseStatus = 'YOK'
      }
      return { ...current, [id]: next }
    })
    setSaveMessage(null)
  }

  function handleSave() {
    if (!hasChanges || attendanceMutation.isPending) return

    const validationError = changedRows
      .map((row) => validateAttendanceDraft(drafts[row.id]!, row.scholarName))
      .find(Boolean)

    if (validationError) {
      setSaveMessage({ type: 'error', text: validationError })
      return
    }

    attendanceMutation.mutate(changedRows)
  }

  return (
    <section className="panel">
      <h2>Aylık Program Katılım</h2>
      <p className="panel-subtitle">
        {formatPeriod(yearNumber, monthNumber)} dönemindeki eğitimi seçin ve her bursiyer için katıldı veya
        katılmadı işaretleyin. Kızlara veya erkeklere ayrı yapılan eğitimlerde listede yalnızca o bursiyerler
        görünür. Eğitim eklemek veya düzenlemek için <Link to="/">Eğitimler</Link> sayfasını kullanın. Başkan
        kontenjanı bu listeye dahil edilmez.
      </p>

      <div className="filter-toolbar">
        <FilterSelect
          label="Yıl"
          value={year}
          onChange={(value) => {
            setYear(value)
            setProgramFilter('')
            setSaveMessage(null)
          }}
          options={yearOptions(currentYear)}
        />
        <FilterSelect
          label="Ay"
          value={month}
          onChange={(value) => {
            setMonth(value)
            setProgramFilter('')
            setSaveMessage(null)
          }}
          options={buildMonthOptions(monthLabels)}
        />
        {programs.length > 0 && (
          <FilterSelect
            label="Eğitim"
            value={programFilter}
            onChange={(value) => setProgramFilter(value)}
            options={programOptions}
          />
        )}
        <FilterSelect
          label="Katılım"
          value={attendanceFilter}
          onChange={(value) => setAttendanceFilter(value as AttendanceStatus | '')}
          options={attendanceFilterOptions}
        />
      </div>

      {selectedProgram && (
        <p className="panel-subtitle">
          <strong>{selectedProgram.name}</strong> · {formatIsoDate(selectedProgram.programDate)} · Katılımcılar:{' '}
          {programGenderLabel(selectedProgram.gender)}
        </p>
      )}

      <div className="toolbar">
        <TableSearchBar
          value={search}
          onChange={setSearch}
          placeholder="Bursiyer veya program ara…"
          resultCount={filtered.length}
        />
      </div>

      <FilterChips count={filtered.length} canReset={canReset} onReset={() => {
        setSearch('')
        setAttendanceFilter('')
        columns.reset()
      }}>
        {attendanceFilter !== '' && (
          <ActiveFilterChip
            label="Katılım:"
            value={attendanceLabel(attendanceFilter)}
            onRemove={() => setAttendanceFilter('')}
          />
        )}
      </FilterChips>

      {programsQuery.error && <p className="error">Eğitim listesi alınamadı.</p>}
      {programsQuery.data && programs.length === 0 && (
        <p>
          Bu ay için eğitim yok. Eğitimi <Link to="/">Eğitimler</Link> sayfasından ekleyin.
        </p>
      )}

      {(isLoading || programsQuery.isLoading) && <p>Yükleniyor…</p>}
      {error && <p className="error">Katılım listesi alınamadı.</p>}

      {data && programs.length > 0 && programRows.length === 0 && (
        <p>İşaretlenecek aktif bursiyer yok.</p>
      )}

      {programRows.length > 0 && (
        <div className="table-scroll">
        <table className="data-table data-table--nowrap">
          <thead>
            <tr>
              <ColumnFilterHeader {...filterHeaderProps(columns, 'name', 'Bursiyer')} />
              <ColumnFilterHeader {...filterHeaderProps(columns, 'program', 'Program')} />
              <ColumnFilterHeader {...filterHeaderProps(columns, 'date', 'Tarih')} />
              <ColumnFilterHeader {...filterHeaderProps(columns, 'attendance', 'Katılım')} />
              <ColumnFilterHeader {...filterHeaderProps(columns, 'excuse', 'Mazeret')} />
              <ColumnFilterHeader {...filterHeaderProps(columns, 'excuseStatus', 'Maz. dr.')} />
              <ColumnFilterHeader {...filterHeaderProps(columns, 'payment', 'Ödeme')} />
            </tr>
          </thead>
          <tbody>
            {filtered.length === 0 && (
              <tr>
                <td colSpan={7}>Bu dönem için arama kriterlerine uygun kayıt yok.</td>
              </tr>
            )}
            {filtered.map((row) => {
              const draft = drafts[row.id] ?? draftFromRow(row)
              const attended = draft.attendanceStatus === 'KATILDI'
              const paymentEligible = isPaymentEligible(draft.attendanceStatus, draft.excuseStatus)
              const excuseRequired = needsExcuseText(draft)
              const excuseInvalid = excuseRequired && !draft.excuseText.trim()

              return (
                <tr key={row.id}>
                  <td className="cell-clip" title={row.scholarName}>
                    {row.scholarName}
                  </td>
                  <td className="cell-clip" title={row.programName}>
                    {row.programName}
                  </td>
                  <td>{formatIsoDate(row.programDate)}</td>
                  <td>
                    <div className="attendance-toggle" role="group" aria-label={`${row.scholarName} katılım`}>
                      <button
                        type="button"
                        className={attended ? 'is-attended' : ''}
                        aria-pressed={attended}
                        onClick={() => updateDraft(row.id, { attendanceStatus: 'KATILDI' })}
                      >
                        Katıldı
                      </button>
                      <button
                        type="button"
                        className={!attended ? 'is-missed' : ''}
                        aria-pressed={!attended}
                        onClick={() => updateDraft(row.id, { attendanceStatus: 'KATILMADI' })}
                      >
                        Katılmadı
                      </button>
                    </div>
                  </td>
                  <td>
                    <input
                      type="text"
                      className={`inline-field${excuseInvalid ? ' inline-field--error' : ''}`}
                      value={draft.excuseText}
                      disabled={attended}
                      onChange={(e) => updateDraft(row.id, { excuseText: e.target.value })}
                      placeholder={attended ? '—' : excuseRequired ? 'Açıklama zorunlu' : 'Açıklama'}
                    />
                  </td>
                  <td>
                    <select
                      className="inline-field"
                      value={draft.excuseStatus}
                      disabled={attended}
                      onChange={(e) =>
                        updateDraft(row.id, { excuseStatus: e.target.value as ExcuseStatus })
                      }
                    >
                      {excuseStatusOptions.map((option) => (
                        <option key={option.value} value={option.value}>
                          {option.label}
                        </option>
                      ))}
                    </select>
                  </td>
                  <td>
                    <span className={`badge ${paymentEligible ? 'badge--success' : 'badge--muted'}`}>
                      {paymentEligible ? 'Ödenir' : 'Ödenmez'}
                    </span>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
        </div>
      )}

      {programRows.length > 0 && (
        <div className="form-actions">
          <LoadingButton
            loading={attendanceMutation.isPending}
            disabled={!hasChanges || isLoading}
            onClick={handleSave}
          >
            Değişiklikleri Kaydet
          </LoadingButton>
        </div>
      )}

      {saveMessage && (
        <Snackbar
          message={saveMessage.text}
          severity={saveMessage.type}
          onClose={() => setSaveMessage(null)}
        />
      )}
    </section>
  )
}
