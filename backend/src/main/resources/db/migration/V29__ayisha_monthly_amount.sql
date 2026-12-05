UPDATE scholars
SET monthly_amount = 5000.00,
    updated_at = NOW()
WHERE first_name = 'Ayisha Abdallah'
  AND last_name = 'Muktar';
