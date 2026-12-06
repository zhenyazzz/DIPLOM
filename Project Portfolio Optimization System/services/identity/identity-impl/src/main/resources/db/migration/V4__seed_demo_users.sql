INSERT INTO identity.users (id, email, display_name, password_hash, role_id, blocked, created_at, updated_at)
VALUES
    (
        '00000000-0000-4000-8000-000000000021',
        'initiator@portfolio.local',
        'Иван Инициаторов',
        '$2b$10$aZ8G3hexJX.3Fy87FYEUIetIZQ/NpF0N0Vuj9.zxIH6HtzeMviqiO',
        '00000000-0000-4000-8000-000000000011',
        FALSE, NOW(), NOW()
    ),
    (
        '00000000-0000-4000-8000-000000000022',
        'analyst@portfolio.local',
        'Анна Аналитикова',
        '$2b$10$aZ8G3hexJX.3Fy87FYEUIetIZQ/NpF0N0Vuj9.zxIH6HtzeMviqiO',
        '00000000-0000-4000-8000-000000000012',
        FALSE, NOW(), NOW()
    ),
    (
        '00000000-0000-4000-8000-000000000023',
        'decision@portfolio.local',
        'Дмитрий Решаев',
        '$2b$10$aZ8G3hexJX.3Fy87FYEUIetIZQ/NpF0N0Vuj9.zxIH6HtzeMviqiO',
        '00000000-0000-4000-8000-000000000013',
        FALSE, NOW(), NOW()
    ),
    (
        '00000000-0000-4000-8000-000000000024',
        'ops.admin@portfolio.local',
        'Ольга Админова',
        '$2b$10$aZ8G3hexJX.3Fy87FYEUIetIZQ/NpF0N0Vuj9.zxIH6HtzeMviqiO',
        '00000000-0000-4000-8000-000000000014',
        FALSE, NOW(), NOW()
    ),
    (
        '00000000-0000-4000-8000-000000000025',
        'manager@portfolio.local',
        'Пётр Менеджеров',
        '$2b$10$aZ8G3hexJX.3Fy87FYEUIetIZQ/NpF0N0Vuj9.zxIH6HtzeMviqiO',
        '00000000-0000-4000-8000-000000000011',
        FALSE, NOW(), NOW()
    )
ON CONFLICT (email) DO NOTHING;
