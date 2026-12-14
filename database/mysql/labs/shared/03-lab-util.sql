-- Helper used by lab solution scripts: runs one statement and reports OK or the error,
-- so scripts can demonstrate failing statements (constraint violations etc.) without stopping.
--   CALL try_sql('INSERT INTO product (sku, name, category_id, price) VALUES (''X'', ''x'', 1, -5)');
USE shop;
DROP PROCEDURE IF EXISTS try_sql;
DELIMITER //
CREATE PROCEDURE try_sql(IN p_sql TEXT)
BEGIN
  DECLARE EXIT HANDLER FOR SQLEXCEPTION
  BEGIN
    GET DIAGNOSTICS CONDITION 1 @err_no = MYSQL_ERRNO, @err_state = RETURNED_SQLSTATE, @err_msg = MESSAGE_TEXT;
    SELECT LEFT(p_sql, 80) AS statement, 'ERROR' AS result, @err_no AS errno, @err_state AS sql_state, @err_msg AS message;
  END;
  SET @try_sql = p_sql;
  PREPARE try_stmt FROM @try_sql;
  EXECUTE try_stmt;
  SET @try_rows = ROW_COUNT();
  DEALLOCATE PREPARE try_stmt;
  SELECT LEFT(p_sql, 80) AS statement, 'OK' AS result, @try_rows AS rows_affected;
END //
DELIMITER ;
