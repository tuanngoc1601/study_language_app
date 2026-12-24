import { useMemo, useState } from "react";
import { Link } from "react-router";
import { PageHeader } from "@/app/layout/PageHeader";
import { Alert, AlertDescription } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useDecks } from "@/features/decks/api";
import { browserTimeZone } from "@/features/practice/api";
import { useHistory, type SessionSummary } from "./api";
import { deckLabel, directionLabel, formatTime, groupByDay } from "./format";

export function HistoryPage() {
  const history = useHistory();
  const decks = useDecks();
  const timeZone = browserTimeZone();
  const items = useMemo(
    () => history.data?.pages.flatMap((p) => p.items ?? []) ?? [],
    [history.data],
  );
  const [now] = useState(() => new Date());
  const groups = groupByDay(items, now, timeZone);

  return (
    <>
      <PageHeader title="Lịch sử" />
      {history.isPending || decks.isPending ? (
        <div className="space-y-3" aria-busy="true">
          <Skeleton className="h-6 w-40" />
          <Skeleton className="h-16 w-full" />
          <Skeleton className="h-16 w-full" />
        </div>
      ) : history.isError ? (
        <Alert variant="destructive">
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            Không tải được lịch sử.
            <Button
              variant="outline"
              className="h-11"
              onClick={() => void history.refetch()}
            >
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : items.length === 0 ? (
        <div className="space-y-4">
          <p className="text-muted-foreground">Chưa có phiên luyện tập nào</p>
          <Button asChild className="h-11">
            <Link to="/practice">Bắt đầu luyện tập</Link>
          </Button>
        </div>
      ) : (
        <div className="space-y-6">
          {groups.map((group) => (
            <section key={group.key} className="space-y-2">
              <h2 className="text-sm font-medium text-muted-foreground">
                {group.label}
              </h2>
              <ul className="space-y-2">
                {group.items.map((session) => (
                  <li key={session.id}>
                    <SessionRow
                      session={session}
                      decks={decks.isError ? undefined : decks.data}
                      timeZone={timeZone}
                    />
                  </li>
                ))}
              </ul>
            </section>
          ))}
          {history.hasNextPage && (
            <Button
              variant="outline"
              className="h-11"
              disabled={history.isFetchingNextPage}
              onClick={() => void history.fetchNextPage()}
            >
              Xem thêm
            </Button>
          )}
        </div>
      )}
    </>
  );
}

function SessionRow({
  session,
  decks,
  timeZone,
}: {
  session: SessionSummary;
  /** undefined khi không tải được bộ từ: bỏ phần tên bộ thay vì ghi sai là đã xóa. */
  decks: Parameters<typeof deckLabel>[1] | undefined;
  timeZone: string;
}) {
  const time = formatTime(session.startedAt ?? "", timeZone);
  const direction = directionLabel(session.direction);
  const label = decks ? deckLabel(session, decks) : undefined;
  return (
    <Link
      to={`/history/${session.id}`}
      aria-label={["Phiên " + time, direction, label, `${session.score} điểm`]
        .filter(Boolean)
        .join(", ")}
      className="flex min-h-11 flex-wrap items-center justify-between gap-x-4 gap-y-1 rounded-lg border bg-card px-4 py-3 text-card-foreground hover:bg-accent"
    >
      <span className="min-w-0 break-words">
        {[time, direction, label].filter(Boolean).join(" · ")}
      </span>
      <span className="text-sm text-muted-foreground">
        <span>
          {session.answeredCount}/{session.questionCount} câu
        </span>
        {" · "}
        <span>{session.score} điểm</span>
      </span>
    </Link>
  );
}
