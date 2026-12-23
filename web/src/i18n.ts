export type Language = 'en' | 'zh-CN' | 'ja'
const messages: Record<Exclude<Language, 'en'>, Record<string, string>> = {
  'zh-CN': {
    'Time zone': '时区',
    'Continue to booking': '继续预约',
    'Transfer at risk': '接续有风险',
    'Checked': '已核对',
    'RECENT': '近期观测',
    'STALE': '观测已过期',
    'UNKNOWN': '未知',
    'PLANNED': '计划时刻',
    'Replan remaining': '重新规划剩余行程',
    'Update remaining': '更新剩余行程',
    'Check seats': '核对座位', 'Transfers': '换乘',
    'Load more trips': '加载更多班次', 'Loading': '加载中',
    'Start replacement': '开始改乘',
    'Replacement progress': '改乘进度',
    'Closing keeps confirmed reservations.': '关闭后已确认的预约将保留。',
    'Awaiting confirmation': '等待确认',
    'Confirm segment': '确认此段',
    'No seats available': '暂无座位',
    'Close replacement': '关闭改乘',

    'Find replacement': '查找改乘方案', 'Ask assistant': '询问助手', 'No available alternative': '暂无可预约的替代方案',
    'Your original ticket is invalid. Confirm each new seat separately.': '原车票已失效，请逐段确认新座位。',
    'Vehicle unavailable': '车辆不可用', 'Weather disruption': '天气影响', 'Operational disruption': '运营调整', 'Service disruption': '服务中断',
    'Specify journey details': '指定行程详情', 'Origin': '出发站', 'Destination': '目的站', 'Departure in local time': '本地出发时间',
    'Journey planner': '行程规划', 'From': '出发站', 'To': '目的站', 'Depart after': '出发时间',
    'Find earliest arrival': '查找最早到达', 'Earliest arrival': '最早到达', 'Fewest transfers': '最少换乘',
    'Arrival': '到达', 'Shuttle': '班车', 'Walk': '步行', 'Book': '预约', 'My bookings': '我的预约',
    'Reserve a seat': '预约座位', 'Trip': '班次', 'Select a trip': '选择班次', 'Seat': '座位',
    'Reserve': '确认预约', 'Get ticket': '获取车票', 'Cancel': '取消', 'Sign in': '登录',
    'Username': '用户名', 'Password': '密码', 'Continue': '继续', 'Sign out': '退出登录'
  },
  ja: {
    'Replan remaining': '残りの経路を再検索',
    'Update remaining': '残りの経路を更新',
    'Check seats': '空席を確認', 'Transfers': '乗り換え',
    'Load more trips': '便をさらに表示', 'Loading': '読み込み中',
    'Start replacement': '代替便の予約を開始',
    'Replacement progress': '代替便の予約状況',
    'Closing keeps confirmed reservations.': '閉じても確定済みの予約は保持されます。',
    'Awaiting confirmation': '確認待ち',
    'Confirm segment': '区間を確定',
    'No seats available': '空席なし',
    'Close replacement': '代替便の予約を閉じる',

    'Find replacement': '代替便を検索', 'Ask assistant': 'アシスタントに質問', 'No available alternative': '予約可能な代替便がありません',
    'Your original ticket is invalid. Confirm each new seat separately.': '元の乗車券は無効です。新しい座席を区間ごとに確認してください。',
    'Vehicle unavailable': '車両利用不可', 'Weather disruption': '悪天候', 'Operational disruption': '運行上の変更', 'Service disruption': '運行中断',
    'Specify journey details': '経路の詳細を指定', 'Origin': '出発駅', 'Destination': '到着駅', 'Departure in local time': '現地の出発時刻',
    'Journey planner': '経路検索', 'From': '出発駅', 'To': '到着駅', 'Depart after': '出発時刻',
    'Find earliest arrival': '最早到着を検索', 'Earliest arrival': '最早到着', 'Fewest transfers': '乗換最少',
    'Arrival': '到着', 'Shuttle': 'シャトル', 'Walk': '徒歩', 'Book': '予約', 'My bookings': '予約一覧',
    'Reserve a seat': '座席を予約', 'Trip': '便', 'Select a trip': '便を選択', 'Seat': '座席',
    'Reserve': '予約する', 'Get ticket': '乗車券を取得', 'Cancel': 'キャンセル', 'Sign in': 'ログイン',
    'Username': 'ユーザー名', 'Password': 'パスワード', 'Continue': '続ける', 'Sign out': 'ログアウト'
  }
}
export function translate(language: Language, key: string): string {
  return language === 'en' ? key : messages[language][key] ?? key
}
