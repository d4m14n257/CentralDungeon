import { useEffect, useRef } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'

import { cn } from '@/lib/utils'
import {
  WEEKDAYS,
  formatMinutes,
  localWeekMinuteToUtc,
  splitBlockByDay,
  utcWeekMinuteToLocal,
  weekdayName,
  type WeekBlock,
} from '@/lib/date'

import type { WeeklyCommitment } from '../types'

/** How tall one hour is. The whole day fits without scrolling inside the grid's own container. */
const PX_PER_HOUR = 26

/** Colours of a block by who it belongs to: the reader directs it, plays at it, or is building it now. */
const ROLE_CLASSES = {
  Master: 'bg-slot-master-bg text-slot-master-fg',
  // The ring is what keeps it a shape: the soft fill alone is almost the colour of the page in either theme.
  Player: 'bg-state-active-bg text-state-active-fg ring-state-active-dot ring-1 ring-inset',
  new: 'bg-state-open-bg text-state-open-fg ring-state-open-dot ring-1',
} as const

/** Hours in a day, which is how many rows the grid has and how many cells a day column offers. */
const HOURS = Array.from({ length: 24 }, (_, hour) => hour)

/** One drawn rectangle: a piece of a commitment that falls on one day. */
interface Piece {
  key: string
  dayIndex: number
  /** Minutes from midnight to where it starts, in the reader's zone. */
  startMinuteOfDay: number
  durationMinutes: number
  top: number
  height: number
  label: string
  role: WeeklyCommitment['role'] | 'new'
  title: string
  /** Where the block leads, when the grid is a shortcut as well as a picture. */
  href: string | null
}

/** What the grid needs to draw a week, and optionally to let somebody claim an hour of it. */
export interface WeeklyScheduleGridProps {
  /** Everything the reader is already committed to, as the API sent it: UTC minutes from Monday 00:00. */
  commitments: WeeklyCommitment[]
  /** The IANA zone to draw it in — from the profile, or the browser's. */
  timeZone: string
  /**
   * Blocks belonging to the table being built right now, drawn in the accent so they read as
   * *yours, being added* rather than as something already committed. In UTC, like the rest.
   */
  pending?: WeekBlock[]
  /**
   * Called with the UTC minute of an hour the reader clicked, when the grid is interactive.
   *
   * Omit it and the grid is read-only — which is what `/my/schedule` wants and what the wizard does
   * not: finding the gap and taking it should be the same gesture.
   */
  onPickHour?: (utcStartMinute: number) => void
  /**
   * Where a block leads when it is clicked, resolved per commitment.
   *
   * Given it, every rectangle is a shortcut to its table — which is what somebody looking at their
   * week wants next, and it saves reading the name off the grid to then go find it in a list.
   *
   * **The wizard deliberately does not pass it**: navigating away mid-form would throw away a
   * half-filled table, and there the click already means something else (claiming the hour).
   */
  linkFor?: (commitment: WeeklyCommitment) => string
}

/**
 * The reader's week as a grid: seven day columns, twenty-four hour rows, and a rectangle for every
 * stretch they have committed.
 *
 * **It draws what the rule measures.** The blocks are the same intervals the server compares to refuse a
 * clash, so an hour that looks free here is an hour the server will accept — which is the whole
 * reason the screen exists. A master building a table can see the evenings they have already given
 * away instead of finding out by being refused.
 *
 * **Everything is converted once, here, from UTC**. A Tuesday-night table in America is
 * Wednesday in UTC, and a block that crosses midnight is drawn as two rectangles, on the two days it
 * actually touches — the same wrap the backend does when it compares.
 *
 * When `onPickHour` is given every free hour is a real button, one per cell, rather than a click
 * handler doing arithmetic on where the pointer landed: an hour of the week is a thing you should be
 * able to reach with a keyboard and hear named by a screen reader.
 *
 * @param props.commitments what the reader already has on
 * @param props.timeZone    the zone to draw it in
 * @param props.pending     blocks of the table being built, drawn apart from the rest
 * @param props.onPickHour  what to do with an hour the reader claims. Omit for a read-only grid
 */
export function WeeklyScheduleGrid({ commitments, timeZone, pending = [], onPickHour, linkFor }: WeeklyScheduleGridProps) {
  const { t, i18n } = useTranslation('tables')

  const pieces: Piece[] = []
  for (const commitment of commitments) {
    for (const block of commitment.blocks) {
      const localStart = utcWeekMinuteToLocal(block.startMinute, timeZone)
      for (const [index, part] of splitBlockByDay({ ...block, startMinute: localStart }).entries()) {
        pieces.push({
          key: `${commitment.tableId}-${block.startMinute}-${index}`,
          dayIndex: part.dayIndex,
          startMinuteOfDay: part.startMinuteOfDay,
          durationMinutes: part.durationMinutes,
          top: (part.startMinuteOfDay / 60) * PX_PER_HOUR,
          height: (part.durationMinutes / 60) * PX_PER_HOUR,
          label: commitment.tableName,
          role: commitment.role,
          title: `${commitment.tableName} — ${t(`schedule.role.${commitment.role}`)}`,
          href: linkFor ? linkFor(commitment) : null,
        })
      }
    }
  }
  for (const [blockIndex, block] of pending.entries()) {
    const localStart = utcWeekMinuteToLocal(block.startMinute, timeZone)
    for (const [index, part] of splitBlockByDay({ ...block, startMinute: localStart }).entries()) {
      pieces.push({
        key: `pending-${blockIndex}-${index}`,
        dayIndex: part.dayIndex,
        startMinuteOfDay: part.startMinuteOfDay,
        durationMinutes: part.durationMinutes,
        top: (part.startMinuteOfDay / 60) * PX_PER_HOUR,
        height: (part.durationMinutes / 60) * PX_PER_HOUR,
        label: t('schedule.thisTable'),
        role: 'new',
        title: t('schedule.thisTable'),
        // The table being built has nowhere to lead: it does not exist yet.
        href: null,
      })
    }
  }

  /** Which hours already have something on them, so a free cell can be told from a taken one. */
  const taken = new Set<string>()
  for (const piece of pieces) {
    const firstHour = Math.floor(piece.top / PX_PER_HOUR)
    const lastHour = Math.ceil((piece.top + piece.height) / PX_PER_HOUR) - 1
    for (let hour = firstHour; hour <= lastHour; hour++) {
      taken.add(`${piece.dayIndex}-${hour}`)
    }
  }

  // The grid keeps its own scroll and opens on the hours that have something on them. A week that
  // starts at 00:00 buries the evening this community actually plays at under seven empty rows, and
  // the first thing anybody would do is scroll past them.
  const viewport = useRef<HTMLDivElement>(null)
  const firstBusyHour = pieces.length > 0 ? Math.min(...pieces.map((piece) => Math.floor(piece.top / PX_PER_HOUR))) : 18
  useEffect(() => {
    viewport.current?.scrollTo({ top: Math.max(0, firstBusyHour - 1) * PX_PER_HOUR, behavior: 'instant' })
  }, [firstBusyHour])

  return (
    <>
      {/* From `md` up, the grid; below it, the same week as a list by day. */}
      <div ref={viewport} className="border-border hidden max-h-[70vh] overflow-auto rounded-lg border md:block">
        {/* 42rem: seven day columns that still fit a block label, plus the hour gutter of 3.5rem. */}
        <div className="grid min-w-[44rem] grid-cols-[4.5rem_repeat(7,1fr)]">
          <span aria-hidden className="border-border bg-raised sticky top-0 z-10 border-r border-b" />
          {WEEKDAYS.map((day) => (
            <span
              key={day}
              className="border-border bg-raised text-fg-muted sticky top-0 z-10 border-b px-1 py-1.5 text-center text-xs font-medium"
            >
              {weekdayName(day, i18n.language, 'short')}
            </span>
          ))}

          <div className="border-border border-r">
            {HOURS.map((hour) => (
              <div
                key={hour}
                className="text-fg-subtle border-border flex items-start justify-end border-b pr-1.5 text-2xs tabular-nums"
                style={{ height: PX_PER_HOUR }}
              >
                {formatMinutes(hour * 60, i18n.language)}
              </div>
            ))}
          </div>

          {WEEKDAYS.map((day, dayIndex) => (
            <div key={day} className="border-border relative border-r last:border-r-0">
              {HOURS.map((hour) => {
                const isTaken = taken.has(`${dayIndex}-${hour}`)
                const label = `${weekdayName(day, i18n.language)} ${formatMinutes(hour * 60, i18n.language)}`
                return onPickHour && !isTaken ? (
                  <button
                    key={hour}
                    type="button"
                    aria-label={t('schedule.pickHour', { slot: label })}
                    onClick={() => onPickHour(localWeekMinuteToUtc(dayIndex * 24 * 60 + hour * 60, timeZone))}
                    className="border-border hover:bg-accent block w-full border-b"
                    style={{ height: PX_PER_HOUR }}
                  />
                ) : (
                  <div key={hour} className="border-border border-b" style={{ height: PX_PER_HOUR }} />
                )
              })}

              {pieces
                .filter((piece) => piece.dayIndex === dayIndex)
                .map((piece) => {
                  const shape = cn(
                    'text-2xs absolute inset-x-0.5 overflow-hidden rounded-sm px-1 py-0.5 leading-tight',
                    ROLE_CLASSES[piece.role],
                  )
                  // A block with nowhere to go must not eat the click of the free hour underneath it,
                  // which is what `pointer-events-none` is for. One that leads somewhere is a link and
                  // has to take it.
                  return piece.href ? (
                    <Link
                      key={piece.key}
                      to={piece.href}
                      title={piece.title}
                      aria-label={piece.title}
                      className={cn(shape, 'hover:ring-brand-fg block hover:ring-2')}
                      style={{ top: piece.top, height: piece.height }}
                    >
                      {piece.label}
                    </Link>
                  ) : (
                    <span
                      key={piece.key}
                      title={piece.title}
                      className={cn(shape, 'pointer-events-none')}
                      style={{ top: piece.top, height: piece.height }}
                    >
                      {piece.label}
                    </span>
                  )
                })}
            </div>
          ))}
        </div>
      </div>
      <WeeklyScheduleDayList pieces={pieces} />
    </>
  )
}

/** Compact length of a block: "3 h", "45 min", "2 h 45 min", in the reader's language. */
function formatDuration(minutes: number, locale: string): string {
  const unit = (value: number, name: 'hour' | 'minute') =>
    new Intl.NumberFormat(locale, { style: 'unit', unit: name, unitDisplay: 'short' }).format(value)
  const hours = Math.floor(minutes / 60)
  const rest = minutes % 60
  return [hours > 0 && unit(hours, 'hour'), rest > 0 && unit(rest, 'minute')].filter(Boolean).join(' ')
}

/**
 * The same week as {@link WeeklyScheduleGrid}'s pieces, written out by day for a phone.
 *
 * Each day that has something on it gets its blocks in order — hour, length and table — readable
 * whole, without scrolling sideways or cutting a name short. **Days with nothing on them are
 * left out**: seven headings with "nothing" under most of them is the grid's emptiness all over
 * again. Hours are not claimed here: in the wizard the slot is added with the editor beside it.
 *
 * @param props.pieces the drawn pieces of the week, which carry their day, start and length
 */
function WeeklyScheduleDayList({ pieces }: { pieces: Piece[] }) {
  const { t, i18n } = useTranslation('tables')

  return (
    <div className="space-y-4 md:hidden">
      {WEEKDAYS.map((day, dayIndex) => {
        const ofDay = pieces.filter((piece) => piece.dayIndex === dayIndex).sort((a, b) => a.startMinuteOfDay - b.startMinuteOfDay)
        if (ofDay.length === 0) return null
        return (
          <section key={day} className="space-y-2">
            <h3 className="section-label">{weekdayName(day, i18n.language)}</h3>
            <ul className="list-divided">
              {ofDay.map((piece) => (
                <li key={piece.key} className="flex flex-wrap items-center gap-x-3 gap-y-1 px-4 py-2.5">
                  <span aria-hidden className={cn('inline-block size-3 shrink-0 rounded-sm', ROLE_CLASSES[piece.role])} />
                  <span className="shrink-0 text-sm tabular-nums">
                    {formatMinutes(piece.startMinuteOfDay, i18n.language)}–
                    {formatMinutes(piece.startMinuteOfDay + piece.durationMinutes, i18n.language)}
                  </span>
                  <span className="text-fg-muted shrink-0 text-xs">{formatDuration(piece.durationMinutes, i18n.language)}</span>
                  {piece.href ? (
                    <Link to={piece.href} className="min-w-0 flex-1 basis-40 wrap-anywhere hover:underline">
                      {piece.label}
                    </Link>
                  ) : (
                    <span className="min-w-0 flex-1 basis-40 wrap-anywhere">{piece.label}</span>
                  )}
                  {piece.role !== 'new' && <span className="text-fg-subtle shrink-0 text-xs">{t(`schedule.role.${piece.role}`)}</span>}
                </li>
              ))}
            </ul>
          </section>
        )
      })}
    </div>
  )
}
