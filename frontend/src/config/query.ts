import { MutationCache, QueryClient } from '@tanstack/react-query'
import { toast } from 'sonner'

import i18n from '@/providers/i18n'
import { ApiError } from '@/types/api'

/** Per-data staleTime policy - the default of 0 is what causes a trickle of needless refetches. */
export const staleTime = {
  catalogs: 60 * 60 * 1000,
  tableList: 30_000,
  tableDetail: 60_000,
  notifications: Infinity,
  profile: 5 * 60 * 1000,
  /** A person's own files and a table's attachments: they change when somebody acts, not on their own. */
  files: 60_000,
  /** What a table asks and what came in: same shape as files — somebody publishes, somebody answers. */
  tasks: 60_000,
  /**
   * The shared admin tray. Short on purpose: it is the one listing whose rows are taken away
   * by **somebody else**, so anything an admin is about to press may already belong to a colleague.
   */
  queue: 10_000,
} as const

/**
 * The listings that refresh themselves, and how often.
 *
 * **This is the only place in the application with a `refetchInterval` besides `useBackendStatus`,
 * and it is here rather than in the hook for the same reason `staleTime` is**: "how live is this
 * screen" is a decision about the data, not an implementation detail of one query.
 *
 * It exists because of one sentence in the acceptance criteria of the shared tray: an item another admin reserves has to
 * disappear **without the reader reloading the page by hand**. Until now the frontend refreshed only
 * on invalidation after its own mutation, which cannot see what somebody else did — so with what was
 * there, the criterion was simply not met.
 *
 * **15 seconds, plus a refetch when the tab is focused again.** The interval is the floor; the focus
 * refetch is what matters most, because an admin coming back to the tab after reading Discord is
 * exactly the person about to act on a stale row.
 *
 * **A WebSocket push is meant to replace this.** Polling is the
 * honest stopgap: it is one request every fifteen seconds per admin looking at the tray, which for a
 * handful of admins is nothing, and it is deleted in one line when the socket lands.
 */
export const live = {
  /** The shared admin tray: rows leave it because a colleague took them. */
  queue: { refetchInterval: 15_000, refetchOnWindowFocus: true },
  /**
   * The bell: a notification is written by somebody else's act, which no mutation of the reader's can
   * see. A minute is enough for news that is not urgent, and the focus refetch catches the
   * reader coming back to the tab.
   */
  notifications: { refetchInterval: 60_000, refetchOnWindowFocus: true },
} as const

/**
 * The error codes that have a message of their own to show, rendered here from the code and the
 * parameters the backend sent with it.
 *
 * A short list on purpose: a person only reads a specific message when the backend committed to a
 * code for it. `SCHEDULE_CONFLICT` is the first — a clash is refused naming the table it
 * collides with, and answering "could not save" there would hide the one thing the person can
 * actually resolve.
 *
 * Originally the backend's own `detail` was shown verbatim, which meant a Spanish sentence no
 * matter what language the reader had picked.
 */
const EXPLAINED_ERROR_CODES = new Set([
  'SCHEDULE_CONFLICT',
  // The same clash seen by the master accepting somebody. Its own code because the
  // sentence is about a third person: "where you are already committed" is false when what
  // collided is the candidate's week, not the reader's.
  'CANDIDATE_SCHEDULE_CONFLICT',
  // And seen by whoever edits a table run by several: the week that collides is a
  // co-master's, so the sentence names them instead of saying "you".
  'MASTER_SCHEDULE_CONFLICT',
  // Every refusal of an upload. "Could not save" would be the worst possible answer here:
  // the person picked a file, and what they need to know is which file and why - the type, or the
  // size and the limit. The limit travels as a number of bytes and the sentence is written on this
  // side, in their language and their units.
  'FILE_TOO_LARGE',
  'FILE_TYPE_NOT_ALLOWED',
  'FILE_EMPTY',
  // The three things a table cannot be run without: what is played, where, and when. The
  // wizard blocks all three before sending, so these only surface when somebody reaches the API by
  // another route - and then "could not save" would hide which of the three is missing.
  'TABLE_NEEDS_SYSTEM',
  'TABLE_NEEDS_PLATFORM',
  'TABLE_NEEDS_TAG',
  'TABLE_NEEDS_SCHEDULE',
  // Handing in an answer to a request the master already closed. "Could not save" is the
  // worst possible answer to somebody who just wrote one: retrying will not help, and what they need
  // to know is that the intake ended — which is a fact about the table, not about their connection.
  'TASK_CLOSED',
  // The master editing a request that was closed while the form was open: the screens never offer
  // the edit on a closed request, so this only surfaces from a stale tab or a direct call.
  'TASK_CLOSED_NOT_EDITABLE',
  // The Primary cancelling a public table outright: it is asked for and an admin decides. The screen
  // offers the request there, so this only surfaces when an admin approved the table while the
  // cancel dialog was open.
  'CANCEL_NEEDS_REVIEW',
  // Publishing a library file nobody has said what it is. The admin can fix it in one step -
  // "Change what it is" on the same row - so naming that step is the whole answer; "could not
  // complete the action" left them guessing at something the server knew exactly.
  'FILE_NEEDS_CATEGORY',
  // An admin lowering a table's capacity below the players it already has. Nobody is removed to
  // make the number fit, so the only way out is a bigger number - and saying how many players there
  // are is what tells the admin which one.
  'CAPACITY_BELOW_PLAYERS',
  // A seat count above the platform's cap (an admin setting). The form states the cap beforehand, so this
  // only surfaces when the cap moved while the form was open - and then the number is the answer.
  'MAX_PLAYERS_ABOVE_CAP',
  // Refusals only a direct call to the API can provoke, because the screens offer just what is allowed.
  // They still get a sentence of their own: "could not complete the action" would hide which rule it was.
  'FILE_CATEGORY_NOT_YOURS',
  'FILE_CATEGORY_NOT_PUBLISHABLE',
  'FILE_CANNOT_SELF_PUBLISH',
  'REQUEST_TYPE_NOT_ACCEPTED_HERE',
  // Publishing, hiding or recategorising a library file another admin already published or hid while
  // the row was on screen. The state changed under the reader, so the sentence says what it is now.
  'FILE_ALREADY_PUBLISHED',
  'FILE_NOT_PUBLISHED',
  // The two onboarding doors stay distinct: the screens only reach the right one, so these surface
  // when a stale tab or a direct call hits the wrong door - and then the sentence says which.
  // A time zone the server does not know: the selector only offers known ones, so this is a stale
  // list or a direct call.
  'INVALID_TIME_ZONE',
  'ONBOARDING_PENDING',
  'ONBOARDING_ALREADY_COMPLETED',
  // A blocked account is sent to its own screen before any toast could matter, but the code is the
  // backend's to send, so it has its sentence like every other.
  'ACCOUNT_BLOCKED',
  // Applying to a table, or accepting a candidate, once every seat is taken. The screen may still show
  // the table as open if the last seat went while it was loaded, so the sentence is the whole answer.
  'TABLE_FULL',
  // Too many tries in a row: uploading or applying past the limit. Retrying at once is refused again, so
  // the sentence says when it will work, from the seconds the server sent.
  'RATE_LIMITED',
])

/**
 * The safety net for every mutation that does not bring its own `onError`, which today is all of
 * them: a write that fails - backend down, a 500, whatever it is - used to say nothing at all. The
 * button simply stopped being "pending" and that was the end of it, with whoever pressed it none the
 * wiser. Queries do not come through here: their four mandatory states
 * already show the error on the screen itself, and repeating it here would be the same notice twice.
 *
 * A particular mutation that needs a more specific message adds its own `onError` on the
 * `useMutation` - React Query calls both, it does not replace this one.
 */
function reportMutationError(
  error: unknown,
  _variables: unknown,
  _onMutateResult: unknown,
  mutation: { meta?: Record<string, unknown> | undefined },
) {
  // A mutation that shows the failure on the screen itself opts out, so the person is not told the
  // same thing twice in two places. The dropzone is the case: what went wrong with the file you just
  // dropped belongs under the drop area, where you are already looking and where it stays while you
  // pick another one - not in a toast that disappears in four seconds.
  if (mutation.meta?.showsItsOwnError === true) {
    return
  }
  if (!(error instanceof ApiError)) {
    toast.error(i18n.t('errors.offline'))
    return
  }
  if (!EXPLAINED_ERROR_CODES.has(error.problem.errorCode)) {
    toast.error(i18n.t('errors.mutationFailed'))
    return
  }
  const { errorCode, errorParams } = error.problem
  // The other table is named only when the actor may see it; without its name the sentence says "another table".
  const key = errorCode === 'MASTER_SCHEDULE_CONFLICT' && !errorParams?.otherTableName ? 'MASTER_SCHEDULE_CONFLICT_UNNAMED' : errorCode
  toast.error(i18n.t(`errors.codes.${key}`, { ...errorParams, defaultValue: i18n.t('errors.mutationFailed') }))
}

/**
 * The application's single QueryClient.
 *
 * Two decisions live in it. Its default `staleTime` is the policy instead of the library's
 * 0, which is what produces the steady drip of refetches - a query declares one only when it differs;
 * and every mutation without its own `onError` gets a toast, so a failed write never ends in silence.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: staleTime.tableList,
      retry: 1,
    },
  },
  mutationCache: new MutationCache({
    onError: reportMutationError,
  }),
})
