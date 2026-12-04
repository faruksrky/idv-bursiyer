import type { GenderFilter } from '../api/client'
import { formatAcademicYearLabel } from './search'

export const programGenderOptions: { value: GenderFilter | ''; label: string }[] = [
  { value: '', label: 'Karma (herkes)' },
  { value: 'KIZ', label: 'Yalnızca kızlar' },
  { value: 'ERKEK', label: 'Yalnızca erkekler' },
]

export function toProgramGender(value: string): GenderFilter | null {
  return value === 'KIZ' || value === 'ERKEK' ? value : null
}

export function programGenderLabel(gender: GenderFilter | null | undefined): string {
  if (gender === 'KIZ') return 'Kızlar'
  if (gender === 'ERKEK') return 'Erkekler'
  return 'Karma'
}

/** Sezon ayları: Ekim → Temmuz. academicYear=2026 → Ekim 2026 … Temmuz 2027. */
export function seasonMonths(academicYear: number): { year: number; month: number }[] {
  return [10, 11, 12, 1, 2, 3, 4, 5, 6, 7].map((month) => ({
    year: month >= 10 ? academicYear : academicYear + 1,
    month,
  }))
}

/** Bir tarihin ait olduğu sezon. Ağustos–Eylül, başlamak üzere olan sezona sayılır. */
export function seasonOfDate(isoDate: string): number {
  const [year, month] = isoDate.split('-').map(Number)
  return month >= 8 ? year : year - 1
}

export function seasonOptions(currentSeason: number) {
  return [currentSeason + 1, currentSeason, currentSeason - 1, currentSeason - 2].map((season) => ({
    value: String(season),
    label: formatAcademicYearLabel(season),
  }))
}
