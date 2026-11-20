//! Macro khai báo enum lưu trong SQLite dạng chữ (TEXT), tránh viết lặp `ToSql`/`FromSql`.
//! Chữ lưu trong DB phải trùng tên serde (`snake_case`) để UI và DB nhất quán; có test kiểm tra.

macro_rules! sql_enum {
    (
        $(#[$meta:meta])*
        $vis:vis enum $name:ident { $($variant:ident => $text:literal),+ $(,)? }
    ) => {
        $(#[$meta])*
        $vis enum $name { $($variant),+ }

        impl $name {
            /// Chữ lưu trong DB.
            pub fn as_str(self) -> &'static str {
                match self { $(Self::$variant => $text),+ }
            }

            /// Mọi giá trị, dùng cho test.
            #[cfg(test)]
            pub const ALL: &'static [Self] = &[$(Self::$variant),+];
        }

        impl rusqlite::types::ToSql for $name {
            fn to_sql(&self) -> rusqlite::Result<rusqlite::types::ToSqlOutput<'_>> {
                Ok(self.as_str().into())
            }
        }

        impl rusqlite::types::FromSql for $name {
            fn column_result(
                value: rusqlite::types::ValueRef<'_>,
            ) -> rusqlite::types::FromSqlResult<Self> {
                match value.as_str()? {
                    $($text => Ok(Self::$variant),)+
                    other => Err(rusqlite::types::FromSqlError::Other(
                        format!("unknown {}: {other}", stringify!($name)).into(),
                    )),
                }
            }
        }
    };
}

pub(crate) use sql_enum;
