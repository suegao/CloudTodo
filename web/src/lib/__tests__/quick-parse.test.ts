import { describe, expect, it } from 'vitest';
import {
  mergeServerParse,
  parseSmartDate,
  parseSmartRepeat,
  parseSmartText,
  parseSmartTime,
  reconcileCancelled,
  tokenKey,
} from '@/lib/quick-parse';
import { addDaysStr, todayStr } from '@/lib/utils';

describe('quick-parse 智能语法解析', () => {
  const today = todayStr();

  it('完整示例：明天下午3点开会 #工作 @项目排期 ! 每周三', () => {
    const p = parseSmartText('明天下午3点开会 #工作 @项目排期 ! 每周三');
    expect(p.title).toBe('开会');
    expect(p.dueDate).toBe(addDaysStr(today, 1));
    expect(p.dueTime).toBe('15:00');
    expect(p.tagNames).toEqual(['工作']);
    expect(p.listName).toBe('项目排期');
    expect(p.important).toBe(true);
    expect(p.priority).toBe(3);
    expect(p.repeatType).toBe('WEEKLY');
    expect(p.repeatWeekdays).toEqual([3]);
  });

  it('取消单项识别后，原文保留在标题中并取消对应字段', () => {
    const raw = '明天开会 !';
    const parsed = parseSmartText(raw);
    const star = parsed.allTokens.find((t) => t.type === 'star')!;
    const cancelled = new Set([tokenKey(star)]);
    const cancelledParsed = parseSmartText(raw, cancelled);
    expect(cancelledParsed.important).toBe(false);
    expect(cancelledParsed.priority).toBe(0);
    expect(cancelledParsed.title).toContain('!');
    expect(cancelledParsed.dueDate).toBe(addDaysStr(today, 1));
  });

  it('reconcileCancelled：输入继续变化后仍保持已取消项', () => {
    const raw = '明天开会 !';
    const parsed = parseSmartText(raw);
    const star = parsed.allTokens.find((t) => t.type === 'star')!;
    const previous = { raw, cancelled: new Set([tokenKey(star)]) };
    const nextRaw = '明天下午3点开会 !';
    const reconciled = reconcileCancelled(previous, nextRaw);
    const next = parseSmartText(nextRaw, reconciled);
    expect(next.important).toBe(false);
    expect(next.dueTime).toBe('15:00');
    expect(next.title).toContain('!');
  });

  it('日期语法：今天/明天/后天/N天后/M月D日/周几/下周几', () => {
    expect(parseSmartDate('今天')).toBe(today);
    expect(parseSmartDate('明天')).toBe(addDaysStr(today, 1));
    expect(parseSmartDate('后天')).toBe(addDaysStr(today, 2));
    expect(parseSmartDate('3天后')).toBe(addDaysStr(today, 3));
    const md = parseSmartDate('11月25日');
    expect(md).toMatch(/^\d{4}-11-25$/);
    const w = parseSmartDate('周三');
    expect(w).toBeTruthy();
    expect(new Date(w! + 'T00:00:00').getDay()).toBe(3);
    const next = parseSmartDate('下周三');
    expect(new Date(next! + 'T00:00:00').getDay()).toBe(3);
    expect(next! > w!).toBe(true);
  });

  it('时间语法：9:30 / 9点 / 下午3点 / 上午9点 / 3点半', () => {
    expect(parseSmartTime('9:30')).toBe('09:30');
    expect(parseSmartTime('9点')).toBe('09:00');
    expect(parseSmartTime('下午3点')).toBe('15:00');
    expect(parseSmartTime('上午9点')).toBe('09:00');
    expect(parseSmartTime('3点半')).toBe('15:30');
    expect(parseSmartTime('25:00')).toBeNull();
  });

  it('重复语法：每天/工作日/每周一/每月15号/每年', () => {
    expect(parseSmartRepeat('每天')).toEqual({ repeatType: 'DAILY' });
    expect(parseSmartRepeat('工作日')).toEqual({ repeatType: 'DAILY', repeatWeekdays: [1, 2, 3, 4, 5] });
    expect(parseSmartRepeat('每周一')).toEqual({ repeatType: 'WEEKLY', repeatWeekdays: [1] });
    expect(parseSmartRepeat('每月15号')).toEqual({ repeatType: 'MONTHLY', repeatDayOfMonth: 15 });
    expect(parseSmartRepeat('每年')).toEqual({ repeatType: 'YEARLY' });
  });

  it('我的一天 与 优先级/重复标记', () => {
    const p = parseSmartText('写周报 我的一天 每天');
    expect(p.myDay).toBe(true);
    expect(p.repeatType).toBe('DAILY');
    expect(p.title).toBe('写周报');
  });

  it('mergeServerParse：服务端结果与本地取消项合并', () => {
    const raw = '明天开会 !';
    const local = parseSmartText(raw);
    const star = local.allTokens.find((t) => t.type === 'star')!;
    const cancelled = new Set([tokenKey(star)]);
    const merged = mergeServerParse(
      raw,
      {
        title: '开会',
        dueDate: addDaysStr(today, 1),
        dueTime: '09:00',
        important: true,
        priority: 3,
        tagNames: [],
        repeatType: 'NONE',
      },
      cancelled,
    );
    expect(merged.title).toBe('开会 !');
    expect(merged.dueDate).toBe(addDaysStr(today, 1));
    // 已取消的星标不得被服务端 important 重新带回
    expect(merged.important).toBe(false);
    expect(merged.priority).toBe(0);
  });
});
