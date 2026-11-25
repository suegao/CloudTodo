/* ============================================================
 * CloudTodo Android 原型模拟数据
 * 与 Web 原型（docs/prototype/web/js/app.js 的 seed()）同源：
 * 相同的分组 / 清单 / 任务 / 步骤 / 附件，日期相对「今天」生成，
 * 保证示例永远新鲜。刷新页面即恢复初始状态。
 * ============================================================ */
'use strict';

/**
 * 生成一套全新模拟数据（每次调用返回独立副本）
 * @returns {{folders:Array, lists:Array, tags:Array, tasks:Array, steps:Array, attachments:Array}}
 */
function buildSeedData() {
  const T = todayStr();
  const D = (n) => addDaysStr(T, n);
  const iso = (dayOffset, hm) => `${D(dayOffset)}T${hm}:00`;

  const folders = [
    { id: 'f1', name: '工作', sortOrder: 10, createdAt: iso(-30, '09:00'), updatedAt: iso(-2, '09:00') },
    { id: 'f2', name: '个人', sortOrder: 20, createdAt: iso(-29, '09:00'), updatedAt: iso(-2, '09:00') },
  ];

  const lists = [
    { id: 'l1', name: '项目排期', icon: '📋', color: '#3b6fd4', folderId: 'f1', sortOrder: 10, createdAt: iso(-28, '10:00'), updatedAt: iso(-2, '10:00') },
    { id: 'l2', name: '日常开发', icon: '💻', color: '#00B7C3', folderId: 'f1', sortOrder: 20, createdAt: iso(-28, '10:00'), updatedAt: iso(-2, '10:00') },
    { id: 'l3', name: '购物清单', icon: '🛒', color: '#107C10', folderId: 'f2', sortOrder: 10, createdAt: iso(-28, '10:00'), updatedAt: iso(-2, '10:00') },
    { id: 'l4', name: '学习笔记', icon: '📚', color: '#8764B8', folderId: null, sortOrder: 30, createdAt: iso(-28, '10:00'), updatedAt: iso(-2, '10:00') },
  ];

  /* 标签（跨清单的用户级标签，一个任务可挂多个） */
  const tags = [
    { id: 'g1', name: '工作', deleted: false, createdAt: iso(-20, '11:00'), updatedAt: iso(-2, '11:00') },
    { id: 'g2', name: '私事', deleted: false, createdAt: iso(-19, '11:00'), updatedAt: iso(-2, '11:00') },
    { id: 'g3', name: '紧急', deleted: false, createdAt: iso(-18, '11:00'), updatedAt: iso(-2, '11:00') },
  ];

  /* 任务字段对齐后端 Todo 实体（dueDate/dueTime/dueEndTime/reminderAt/repeatType…） */
  const tasks = [
    { id: 't1', tagIds: ['g1', 'g3'], title: '整理季度 OKR 评审材料', listId: 'l1', notes: '重点补充 Q4 增长数据与风险项。', dueDate: T, dueTime: '15:00', dueEndTime: '17:00', reminderAt: iso(0, '14:00'), important: true, myDayDate: T, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 10, createdAt: iso(-3, '09:00'), updatedAt: iso(0, '08:30') },
    { id: 't2', tagIds: ['g1'], title: '修复同步冲突时步骤丢失的问题', listId: 'l2', notes: '复现路径：双端同时编辑同一任务的步骤。', dueDate: T, dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: T, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 20, createdAt: iso(-3, '09:00'), updatedAt: iso(0, '08:31') },
    { id: 't3', tagIds: ['g1', 'g3'], title: '回复合作方邮件（合同条款确认）', listId: null, notes: null, dueDate: D(-1), dueTime: '10:00', dueEndTime: '11:30', reminderAt: null, important: true, myDayDate: null, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 30, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00') },
    { id: 't13', tagIds: ['g1'], title: '给客户发送项目进度周报', listId: 'l1', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null, important: true, myDayDate: null, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 40, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00') },
    { id: 't4', tagIds: ['g1'], title: '准备周五周会演示', listId: 'l1', notes: null, dueDate: D(1), dueTime: '10:00', dueEndTime: '11:00', reminderAt: null, important: false, myDayDate: null, completed: false, repeatType: 'WEEKLY', repeatInterval: 1, deleted: false, sortOrder: 50, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00') },
    { id: 't5', tagIds: ['g2'], title: '采购周末露营物资', listId: 'l3', notes: null, dueDate: D(3), dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: null, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 60, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00') },
    { id: 't6', tagIds: ['g2'], title: '阅读《深入浅出 React》第 5 章', listId: 'l4', notes: null, dueDate: D(7), dueTime: '21:00', dueEndTime: '22:30', reminderAt: null, important: false, myDayDate: null, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 70, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00') },
    { id: 't7', tagIds: ['g2'], title: '预约年度体检', listId: null, notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: iso(1, '09:00'), important: false, myDayDate: T, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 80, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '09:00') },
    { id: 't14', title: '晨跑 5 公里', listId: null, notes: null, dueDate: T, dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: T, completed: true, repeatType: 'DAILY', repeatInterval: 1, deleted: false, sortOrder: 85, createdAt: iso(-3, '09:00'), updatedAt: iso(0, '07:40') },
    { id: 't8', title: '写周报', listId: 'l2', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: null, completed: true, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 90, createdAt: iso(-3, '09:00'), updatedAt: iso(-1, '18:00') },
    { id: 't9', title: '更新 API 文档 sync 一节', listId: 'l2', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null, important: true, myDayDate: null, completed: true, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 100, createdAt: iso(-3, '09:00'), updatedAt: iso(-2, '18:00') },
    { id: 't10', title: '缴纳水电费', listId: 'l3', notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: null, completed: true, repeatType: 'NONE', repeatInterval: 1, deleted: false, sortOrder: 110, createdAt: iso(-3, '09:00'), updatedAt: iso(-3, '18:00') },
    { id: 't11', title: '旧版原型页面归档', listId: null, notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: null, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: true, sortOrder: 0, createdAt: iso(-5, '09:00'), updatedAt: iso(-1, '20:00') },
    { id: 't12', title: '过期的临时便签', listId: null, notes: null, dueDate: null, dueTime: null, dueEndTime: null, reminderAt: null, important: false, myDayDate: null, completed: false, repeatType: 'NONE', repeatInterval: 1, deleted: true, sortOrder: 0, createdAt: iso(-6, '09:00'), updatedAt: iso(-2, '20:00') },
  ];

  const steps = [
    { id: 's1', taskId: 't1', title: '汇总各团队数据', completed: true, sortOrder: 10 },
    { id: 's2', taskId: 't1', title: '制作评审 PPT', completed: true, sortOrder: 20 },
    { id: 's3', taskId: 't1', title: '内部预演一遍', completed: false, sortOrder: 30 },
    { id: 's4', taskId: 't2', title: '复现冲突场景', completed: true, sortOrder: 10 },
    { id: 's5', taskId: 't2', title: '补充回归测试', completed: false, sortOrder: 20 },
    { id: 's6', taskId: 't2', title: '修复 SyncService', completed: false, sortOrder: 30 },
    { id: 's7', taskId: 't2', title: '多端验证', completed: false, sortOrder: 40 },
    { id: 's8', taskId: 't5', title: '帐篷 / 防潮垫', completed: false, sortOrder: 10 },
    { id: 's9', taskId: 't5', title: '炉具与燃料', completed: false, sortOrder: 20 },
    { id: 's10', taskId: 't5', title: '食品与饮水', completed: false, sortOrder: 30 },
    { id: 's11', taskId: 't5', title: '头灯与备用电池', completed: false, sortOrder: 40 },
  ];

  const attachments = [
    { id: 'a1', taskId: 't1', name: 'OKR评审材料-v3.docx', size: 493872, createdAt: iso(-2, '11:00') },
    { id: 'a2', taskId: 't1', name: '数据汇总.xlsx', size: 98413, createdAt: iso(-2, '11:05') },
  ];

  return { folders, lists, tags, tasks, steps, attachments };
}

/** 模拟账号 */
const MOCK_USER = { displayName: '演示用户', email: 'demo@cloudtodo.local' };
