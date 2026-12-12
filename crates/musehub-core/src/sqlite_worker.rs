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
