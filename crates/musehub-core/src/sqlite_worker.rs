#![deny(clippy::unwrap_used, clippy::expect_used)]

use musehub_shared::{DomSelectorConfig, SyncMutation};
use rusqlite::{params, Connection, ErrorCode};
use std::path::PathBuf;
use std::sync::mpsc::{self, Sender};
use std::thread;

#[derive(Debug, uniffi::Error)]
pub enum DbError {
    ChannelClosed,
    Sqlite(String),
    Serialization(String),
}

impl std::fmt::Display for DbError {
    fn fmt(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
        match self {
            Self::ChannelClosed => write!(f, "SQLite worker channel closed"),
            Self::Sqlite(e) => write!(f, "SQLite error: {e}"),
            Self::Serialization(e) => write!(f, "Serialization error: {e}"),
        }
    }
}

impl std::error::Error for DbError {}


#[derive(Debug, Clone, uniffi::Record)]
pub struct ProjectSummary {
    pub project_id: String,
    pub project_title: String,
    pub total_delegations: u32,
    pub last_updated_sec: u64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct DelegationNode {
    pub seat_id: String,
    pub role_label: String,
    pub task_count: u32,
    pub active_status: String,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct DelegationEdge {
    pub from_seat: String,
    pub to_seat: String,
    pub handoff_count: u32,
    pub success_count: u32,
    pub failed_count: u32,
    pub avg_duration_ms: u64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct DelegationStep {
    pub step_index: u32,
    pub from_seat: String,
    pub to_seat: String,
    pub task_tag: String,
    pub brief_preview: String,
    pub status: String,
    pub duration_ms: u64,
    pub timestamp_sec: u64,
}

#[derive(Debug, Clone, uniffi::Record)]
pub struct ProjectDelegationGraph {
    pub project_id: String,
    pub project_title: String,
    pub nodes: Vec<DelegationNode>,
    pub edges: Vec<DelegationEdge>,
    pub steps: Vec<DelegationStep>,
}

enum DbCommand {
    SaveSelectorConfig {
        config: DomSelectorConfig,
        reply: Sender<Result<(), DbError>>,
    },
    LoadSelectorConfig {
        reply: Sender<Result<DomSelectorConfig, DbError>>,
    },
    EnqueueMutation {
        mutation: SyncMutation,
        reply: Sender<Result<(), DbError>>,
    },
    FetchPendingMutations {
        limit: usize,
        reply: Sender<Result<Vec<SyncMutation>, DbError>>,
    },
    AckMutations {
        op_ids: Vec<String>,
        reply: Sender<Result<(), DbError>>,
    },
    AppendBatchLog {
        batch_id: String,
        line: String,
        reply: Sender<Result<(), DbError>>,
    },
    UpsertProjectSession {
        project_id: String,
        project_title: String,
        reply: Sender<Result<(), DbError>>,
    },
    RecordDelegationEvent {
        project_id: String,
        project_title: String,
        from_seat: String,
        to_seat: String,
        role_label: String,
        task_tag: String,
        brief_preview: String,
        status: String,
        duration_ms: u64,
        reply: Sender<Result<(), DbError>>,
    },
    ListProjects {
        reply: Sender<Result<Vec<ProjectSummary>, DbError>>,
    },
    GetProjectDelegationGraph {
        project_id: String,
        reply: Sender<Result<ProjectDelegationGraph, DbError>>,
    },
    Shutdown,
}

#[derive(uniffi::Object)]
pub struct SqliteWorker {
    tx: Sender<DbCommand>,
}

impl SqliteWorker {
    pub fn spawn(db_path: PathBuf) -> Result<Self, DbError> {
        let (tx, rx) = mpsc::channel::<DbCommand>();
        let (init_tx, init_rx) = mpsc::channel::<Result<(), DbError>>();

        thread::Builder::new()
            .name("musehub-sqlite-wal".to_string())
            .spawn(move || {
                let conn = match open_and_init(&db_path) {
                    Ok(c) => {
                        let _ = init_tx.send(Ok(()));
                        c
                    }
                    Err(e) => {
                        let _ = init_tx.send(Err(e));
                        return;
                    }
                };

                while let Ok(cmd) = rx.recv() {
                    match cmd {
                        DbCommand::SaveSelectorConfig { config, reply } => {
                            let res = exec_with_disk_recovery(&conn, |c| {
                                let raw = serde_json::to_string(&config)
                                    .map_err(|e| DbError::Serialization(e.to_string()))?;
                                c.execute(
                                    "INSERT INTO kv_config (k, v) VALUES ('dom_selectors', ?1)
                                     ON CONFLICT(k) DO UPDATE SET v = excluded.v",
                                    params![raw],
                                )
                                .map(|_| ())
                                .map_err(|e| DbError::Sqlite(e.to_string()))
                            });
                            let _ = reply.send(res);
                        }
                        DbCommand::LoadSelectorConfig { reply } => {
                            let res = load_selector_config(&conn);
                            let _ = reply.send(res);
                        }
                        DbCommand::EnqueueMutation { mutation, reply } => {
                            let res = exec_with_disk_recovery(&conn, |c| {
                                let raw = serde_json::to_string(&mutation)
                                    .map_err(|e| DbError::Serialization(e.to_string()))?;
                                c.execute(
                                    "INSERT OR REPLACE INTO sync_outbox (op_id, payload_json, created_at)
                                     VALUES (?1, ?2, strftime('%s','now'))",
                                    params![mutation.op_id, raw],
                                )
                                .map(|_| ())
                                .map_err(|e| DbError::Sqlite(e.to_string()))
                            });
                            let _ = reply.send(res);
                        }
                        DbCommand::FetchPendingMutations { limit, reply } => {
                            let res = fetch_pending_mutations(&conn, limit);
                            let _ = reply.send(res);
                        }
                        DbCommand::AckMutations { op_ids, reply } => {
                            let res = ack_mutations(&conn, &op_ids);
                            let _ = reply.send(res);
                        }
                        DbCommand::AppendBatchLog {
                            batch_id,
                            line,
                            reply,
                        } => {
                            let res = exec_with_disk_recovery(&conn, |c| {
                                c.execute(
                                    "INSERT INTO batch_logs (batch_id, line, created_at)
                                     VALUES (?1, ?2, strftime('%s','now'))",
                                    params![batch_id, line],
                                )
                                .map(|_| ())
                                .map_err(|e| DbError::Sqlite(e.to_string()))
                            });
                            let _ = reply.send(res);
                        }
                        DbCommand::UpsertProjectSession {
                            project_id,
                            project_title,
                            reply,
                        } => {
                            let res = upsert_project_session(&conn, &project_id, &project_title);
                            let _ = reply.send(res);
                        }
                        DbCommand::RecordDelegationEvent {
                            project_id,
                            project_title,
                            from_seat,
                            to_seat,
                            role_label,
                            task_tag,
                            brief_preview,
                            status,
                            duration_ms,
                            reply,
                        } => {
                            let res = record_delegation_event(
                                &conn,
                                &project_id,
                                &project_title,
                                &from_seat,
                                &to_seat,
                                &role_label,
                                &task_tag,
                                &brief_preview,
                                &status,
                                duration_ms,
                            );
                            let _ = reply.send(res);
                        }
                        DbCommand::ListProjects { reply } => {
                            let res = list_projects_db(&conn);
                            let _ = reply.send(res);
                        }
                        DbCommand::GetProjectDelegationGraph { project_id, reply } => {
                            let res = get_project_graph_db(&conn, &project_id);
                            let _ = reply.send(res);
                        }
                        DbCommand::Shutdown => break,
                    }
                }
            })
            .map_err(|e| DbError::Sqlite(e.to_string()))?;

        match init_rx.recv() {
            Ok(Ok(())) => Ok(Self { tx }),
            Ok(Err(e)) => Err(e),
            Err(_) => Err(DbError::ChannelClosed),
        }
    }

    pub fn save_selector_config(&self, config: DomSelectorConfig) -> Result<(), DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::SaveSelectorConfig { config, reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    pub fn load_selector_config(&self) -> Result<DomSelectorConfig, DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::LoadSelectorConfig { reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    pub fn enqueue_mutation(&self, mutation: SyncMutation) -> Result<(), DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::EnqueueMutation { mutation, reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    pub fn fetch_pending_mutations(&self, limit: usize) -> Result<Vec<SyncMutation>, DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::FetchPendingMutations { limit, reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    pub fn ack_mutations(&self, op_ids: Vec<String>) -> Result<(), DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::AckMutations { op_ids, reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    pub fn append_batch_log(&self, batch_id: String, line: String) -> Result<(), DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::AppendBatchLog {
                batch_id,
                line,
                reply,
            })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }
}

#[uniffi::export]
impl SqliteWorker {
    #[uniffi::constructor]
    pub fn open(db_path: String) -> Result<Self, DbError> {
        Self::spawn(PathBuf::from(db_path))
    }

    #[uniffi::method(name = "saveSelectorConfig")]
    pub fn uniffi_save_selector_config(&self, config: DomSelectorConfig) -> Result<(), DbError> {
        self.save_selector_config(config)
    }

    #[uniffi::method(name = "loadSelectorConfig")]
    pub fn uniffi_load_selector_config(&self) -> Result<DomSelectorConfig, DbError> {
        self.load_selector_config()
    }

    #[uniffi::method(name = "enqueueMutation")]
    pub fn uniffi_enqueue_mutation(&self, mutation: SyncMutation) -> Result<(), DbError> {
        self.enqueue_mutation(mutation)
    }

    #[uniffi::method(name = "fetchPendingMutations")]
    pub fn uniffi_fetch_pending_mutations(&self, limit: u32) -> Result<Vec<SyncMutation>, DbError> {
        self.fetch_pending_mutations(limit as usize)
    }

    #[uniffi::method(name = "ackMutations")]
    pub fn uniffi_ack_mutations(&self, op_ids: Vec<String>) -> Result<(), DbError> {
        self.ack_mutations(op_ids)
    }

    #[uniffi::method(name = "appendBatchLog")]
    pub fn uniffi_append_batch_log(&self, batch_id: String, line: String) -> Result<(), DbError> {
        self.append_batch_log(batch_id, line)
    }

    #[uniffi::method(name = "upsertProjectSession")]
    pub fn uniffi_upsert_project_session(&self, project_id: String, project_title: String) -> Result<(), DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::UpsertProjectSession {
                project_id,
                project_title,
                reply,
            })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    #[allow(clippy::too_many_arguments)]
    #[uniffi::method(name = "recordDelegationEvent")]
    pub fn uniffi_record_delegation_event(
        &self,
        project_id: String,
        project_title: String,
        from_seat: String,
        to_seat: String,
        role_label: String,
        task_tag: String,
        brief_preview: String,
        status: String,
        duration_ms: u64,
    ) -> Result<(), DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::RecordDelegationEvent {
                project_id,
                project_title,
                from_seat,
                to_seat,
                role_label,
                task_tag,
                brief_preview,
                status,
                duration_ms,
                reply,
            })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    #[uniffi::method(name = "listProjects")]
    pub fn uniffi_list_projects(&self) -> Result<Vec<ProjectSummary>, DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::ListProjects { reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }

    #[uniffi::method(name = "getProjectDelegationGraph")]
    pub fn uniffi_get_project_delegation_graph(&self, project_id: String) -> Result<ProjectDelegationGraph, DbError> {
        let (reply, rx) = mpsc::channel();
        self.tx
            .send(DbCommand::GetProjectDelegationGraph { project_id, reply })
            .map_err(|_| DbError::ChannelClosed)?;
        rx.recv().map_err(|_| DbError::ChannelClosed)?
    }
}

impl Drop for SqliteWorker {
    fn drop(&mut self) {
        let _ = self.tx.send(DbCommand::Shutdown);
    }
}

fn open_and_init(path: &PathBuf) -> Result<Connection, DbError> {
    let conn = Connection::open(path).map_err(|e| DbError::Sqlite(e.to_string()))?;
    conn.execute_batch(
        "PRAGMA journal_mode = WAL;
         PRAGMA synchronous = NORMAL;
         PRAGMA busy_timeout = 5000;
         PRAGMA auto_vacuum = INCREMENTAL;
         CREATE TABLE IF NOT EXISTS kv_config (
             k TEXT PRIMARY KEY,
             v TEXT NOT NULL
         );
         CREATE TABLE IF NOT EXISTS sync_outbox (
             op_id TEXT PRIMARY KEY,
             payload_json TEXT NOT NULL,
             created_at INTEGER NOT NULL
         );
         CREATE TABLE IF NOT EXISTS batch_logs (
             id INTEGER PRIMARY KEY AUTOINCREMENT,
             batch_id TEXT NOT NULL,
             line TEXT NOT NULL,
             created_at INTEGER NOT NULL
         );
         CREATE TABLE IF NOT EXISTS project_sessions (
             project_id TEXT PRIMARY KEY,
             project_title TEXT NOT NULL,
             updated_at INTEGER NOT NULL
         );
         CREATE TABLE IF NOT EXISTS delegation_events (
             id INTEGER PRIMARY KEY AUTOINCREMENT,
             project_id TEXT NOT NULL,
             from_seat TEXT NOT NULL,
             to_seat TEXT NOT NULL,
             role_label TEXT NOT NULL,
             task_tag TEXT NOT NULL,
             brief_preview TEXT NOT NULL,
             status TEXT NOT NULL,
             duration_ms INTEGER NOT NULL,
             created_at INTEGER NOT NULL
         );",
    )
    .map_err(|e| DbError::Sqlite(e.to_string()))?;
    Ok(conn)
}

fn is_disk_full(err_msg: &str) -> bool {
    err_msg.contains("database or disk is full")
        || err_msg.contains("SQLITE_FULL")
        || err_msg.contains(&format!("{:?}", ErrorCode::DiskFull))
}

fn recover_from_sqlite_full(conn: &Connection) {
    let _ = conn.execute_batch(
        "DELETE FROM batch_logs WHERE id IN (
             SELECT id FROM batch_logs ORDER BY id ASC LIMIT 500
         );
         PRAGMA wal_checkpoint(TRUNCATE);
         PRAGMA incremental_vacuum(200);",
    );
}

fn exec_with_disk_recovery<F>(conn: &Connection, op: F) -> Result<(), DbError>
where
    F: Fn(&Connection) -> Result<(), DbError>,
{
    match op(conn) {
        Ok(()) => Ok(()),
        Err(DbError::Sqlite(msg)) if is_disk_full(&msg) => {
            recover_from_sqlite_full(conn);
            op(conn)
        }
        Err(other) => Err(other),
    }
}

fn load_selector_config(conn: &Connection) -> Result<DomSelectorConfig, DbError> {
    let mut stmt = conn
        .prepare("SELECT v FROM kv_config WHERE k = 'dom_selectors'")
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    let mut rows = stmt
        .query([])
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    if let Some(row) = rows.next().map_err(|e| DbError::Sqlite(e.to_string()))? {
        let raw: String = row.get(0).map_err(|e| DbError::Sqlite(e.to_string()))?;
        serde_json::from_str(&raw).map_err(|e| DbError::Serialization(e.to_string()))
    } else {
        Ok(DomSelectorConfig::default())
    }
}

fn fetch_pending_mutations(conn: &Connection, limit: usize) -> Result<Vec<SyncMutation>, DbError> {
    let mut stmt = conn
        .prepare("SELECT payload_json FROM sync_outbox ORDER BY created_at ASC LIMIT ?1")
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    let rows = stmt
        .query_map(params![limit as i64], |r| r.get::<_, String>(0))
        .map_err(|e| DbError::Sqlite(e.to_string()))?;

    let mut out = Vec::new();
    for item in rows {
        let raw = item.map_err(|e| DbError::Sqlite(e.to_string()))?;
        if let Ok(m) = serde_json::from_str::<SyncMutation>(&raw) {
            out.push(m);
        }
    }
    Ok(out)
}

fn ack_mutations(conn: &Connection, op_ids: &[String]) -> Result<(), DbError> {
    let mut stmt = conn
        .prepare("DELETE FROM sync_outbox WHERE op_id = ?1")
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    for id in op_ids {
        let _ = stmt.execute(params![id]);
    }
    Ok(())
}


fn upsert_project_session(conn: &Connection, project_id: &str, project_title: &str) -> Result<(), DbError> {
    let title = if project_title.trim().is_empty() {
        project_id
    } else {
        project_title.trim()
    };
    exec_with_disk_recovery(conn, |c| {
        c.execute(
            "INSERT INTO project_sessions (project_id, project_title, updated_at)
             VALUES (?1, ?2, strftime('%s','now'))
             ON CONFLICT(project_id) DO UPDATE SET
               project_title = excluded.project_title,
               updated_at = excluded.updated_at",
            params![project_id, title],
        )
        .map(|_| ())
        .map_err(|e| DbError::Sqlite(e.to_string()))
    })
}

#[allow(clippy::too_many_arguments)]
fn record_delegation_event(
    conn: &Connection,
    project_id: &str,
    project_title: &str,
    from_seat: &str,
    to_seat: &str,
    role_label: &str,
    task_tag: &str,
    brief_preview: &str,
    status: &str,
    duration_ms: u64,
) -> Result<(), DbError> {
    upsert_project_session(conn, project_id, project_title)?;
    exec_with_disk_recovery(conn, |c| {
        let preview: String = brief_preview.chars().take(160).collect();
        c.execute(
            "INSERT INTO delegation_events
             (project_id, from_seat, to_seat, role_label, task_tag, brief_preview, status, duration_ms, created_at)
             VALUES (?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, strftime('%s','now'))",
            params![
                project_id,
                from_seat,
                to_seat,
                role_label,
                task_tag,
                preview,
                status,
                duration_ms as i64
            ],
        )
        .map(|_| ())
        .map_err(|e| DbError::Sqlite(e.to_string()))
    })
}

fn list_projects_db(conn: &Connection) -> Result<Vec<ProjectSummary>, DbError> {
    let mut stmt = conn
        .prepare(
            "SELECT p.project_id, p.project_title,
                    (SELECT COUNT(*) FROM delegation_events d WHERE d.project_id = p.project_id) AS cnt,
                    p.updated_at
             FROM project_sessions p
             ORDER BY p.updated_at DESC",
        )
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    let rows = stmt
        .query_map([], |r| {
            Ok(ProjectSummary {
                project_id: r.get(0)?,
                project_title: r.get(1)?,
                total_delegations: r.get::<_, i64>(2)?.max(0) as u32,
                last_updated_sec: r.get::<_, i64>(3)?.max(0) as u64,
            })
        })
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    let mut out = Vec::new();
    for item in rows.flatten() {
        out.push(item);
    }
    Ok(out)
}

fn get_project_graph_db(conn: &Connection, project_id: &str) -> Result<ProjectDelegationGraph, DbError> {
    let title: String = conn
        .query_row(
            "SELECT project_title FROM project_sessions WHERE project_id = ?1",
            params![project_id],
            |r| r.get(0),
        )
        .unwrap_or_else(|_| project_id.to_string());

    let mut stmt = conn
        .prepare(
            "SELECT from_seat, to_seat, role_label, task_tag, brief_preview, status, duration_ms, created_at
             FROM delegation_events
             WHERE project_id = ?1
             ORDER BY id ASC",
        )
        .map_err(|e| DbError::Sqlite(e.to_string()))?;
    let rows = stmt
        .query_map(params![project_id], |r| {
            Ok((
                r.get::<_, String>(0)?,
                r.get::<_, String>(1)?,
                r.get::<_, String>(2)?,
                r.get::<_, String>(3)?,
                r.get::<_, String>(4)?,
                r.get::<_, String>(5)?,
                r.get::<_, i64>(6)?.max(0) as u64,
                r.get::<_, i64>(7)?.max(0) as u64,
            ))
        })
        .map_err(|e| DbError::Sqlite(e.to_string()))?;

    use std::collections::BTreeMap;
    let mut node_map: BTreeMap<String, DelegationNode> = BTreeMap::new();
    let mut edge_map: BTreeMap<(String, String), (u32, u32, u32, u64)> = BTreeMap::new();
    let mut steps = Vec::new();

    for (idx, row) in rows.flatten().enumerate() {
        let (from_seat, to_seat, role_label, task_tag, brief_preview, status, duration_ms, ts) = row;
        node_map
            .entry(from_seat.clone())
            .or_insert_with(|| DelegationNode {
                seat_id: from_seat.clone(),
                role_label: if from_seat == "CTR-01" {
                    "Orchestrator".to_string()
                } else {
                    "Worker".to_string()
                },
                task_count: 0,
                active_status: "done".to_string(),
            });
        let target_node = node_map
            .entry(to_seat.clone())
            .or_insert_with(|| DelegationNode {
                seat_id: to_seat.clone(),
                role_label: role_label.clone(),
                task_count: 0,
                active_status: status.clone(),
            });
        target_node.task_count = target_node.task_count.saturating_add(1);
        target_node.active_status = status.clone();
        if !role_label.trim().is_empty() {
            target_node.role_label = role_label.clone();
        }

        let e_entry = edge_map
            .entry((from_seat.clone(), to_seat.clone()))
            .or_insert((0, 0, 0, 0));
        e_entry.0 = e_entry.0.saturating_add(1);
        if status == "done" || status == "success" {
            e_entry.1 = e_entry.1.saturating_add(1);
        } else if status == "failed" || status == "stopped" {
            e_entry.2 = e_entry.2.saturating_add(1);
        }
        e_entry.3 = e_entry.3.saturating_add(duration_ms);

        steps.push(DelegationStep {
            step_index: (idx + 1) as u32,
            from_seat,
            to_seat,
            task_tag,
            brief_preview,
            status,
            duration_ms,
            timestamp_sec: ts,
        });
    }

    let edges = edge_map
        .into_iter()
        .map(|((from_seat, to_seat), (cnt, ok_cnt, fail_cnt, total_dur))| DelegationEdge {
            from_seat,
            to_seat,
            handoff_count: cnt,
            success_count: ok_cnt,
            failed_count: fail_cnt,
            avg_duration_ms: if cnt > 0 { total_dur / cnt as u64 } else { 0 },
        })
        .collect();

    Ok(ProjectDelegationGraph {
        project_id: project_id.to_string(),
        project_title: title,
        nodes: node_map.into_values().collect(),
        edges,
        steps,
    })
}
