// Leaderboards ("leaderboard"): top 25 by team hours, current login streak and invites, plus the caller's own rank
// in each. A streak counts while it is still alive (claimed today or yesterday, UTC), like the Rewards screen shows.
import { addDays, currentStreak, utcDay } from "./daily.ts";

export const TOP = 25;

// deno-lint-ignore no-explicit-any
type Sql = any;

export const hours = (s: number | string | bigint) => Math.round((Number(s) / 3600) * 10) / 10;

export const teamRow = (r: any) => ({ name: r.name as string, hours: hours(r.team_seconds), invites: Number(r.invites) });
export const streakRow = (r: any) => ({ name: r.name as string, streak: Number(r.streak) });

export async function leaderboard(sql: Sql, me: string) {
  const today = utcDay(new Date());
  const yesterday = addDays(today, -1);
  const byHours = await sql`select name, team_seconds, invites from rclient.team_stats order by team_seconds desc, name limit ${TOP}`;
  const byInvites = await sql`select name, team_seconds, invites from rclient.team_stats where invites > 0 order by invites desc, team_seconds desc limit ${TOP}`;
  const byStreak = await sql`
    select name, login_streak as streak from rclient.players
    where login_streak > 0 and login_last_day >= ${yesterday} order by login_streak desc, name limit ${TOP}`;

  const [p] = await sql`select name, login_streak, login_last_day from rclient.players where uuid = ${me}`;
  const [t] = await sql`select team_seconds, invites from rclient.team_stats where uuid = ${me}`;
  const streak = currentStreak(Number(p.login_streak ?? 0), p.login_last_day ? utcDay(new Date(p.login_last_day)) : null, today);
  const teamSeconds = Number(t?.team_seconds ?? 0), invites = Number(t?.invites ?? 0);
  const [rh] = await sql`select count(*) + 1 as r from rclient.team_stats where team_seconds > ${teamSeconds}`;
  const [ri] = await sql`select count(*) + 1 as r from rclient.team_stats where invites > ${invites}`;
  const [rs] = await sql`
    select count(*) + 1 as r from rclient.players where login_streak > ${streak} and login_last_day >= ${yesterday}`;
  return {
    byHours: byHours.map(teamRow),
    byStreak: byStreak.map(streakRow),
    byInvites: byInvites.map(teamRow),
    me: {
      name: p.name as string,
      hours: hours(teamSeconds),
      streak,
      invites,
      rankHours: Number(rh.r),
      rankStreak: Number(rs.r),
      rankInvites: Number(ri.r),
    },
  };
}
