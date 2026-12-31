import sqlite3
import unittest
from device_policy import PLANS, initialize, register, list_devices, remove_after_peer_revocation
class Quotas(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(':memory:')
        initialize(self.db)
    def tearDown(self):
        self.db.close()
    def test_price_cents(self):
        self.assertEqual([PLANS[n][0] for n in range(2, 6)], [299, 404, 508, 658])
    def test_regional_and_annual_prices(self):
        from device_policy import price_minor
        self.assertEqual([price_minor(i,"RUB") for i in range(2,6)], [14900,20100,25300,32800])
        self.assertEqual(price_minor(2,"RUB",12),152000)
        self.assertEqual(price_minor(2,"CAD",12),3050)
    def test_limit_and_release(self):
        self.assertTrue(register(self.db, 'a', 'phone', 'mobile', 2))
        self.assertFalse(register(self.db, 'a', 'phone2', 'mobile', 3))
        self.assertTrue(register(self.db, 'a', 'tv', 'tv', 2))
        self.assertFalse(register(self.db, 'a', 'tv2', 'tv', 2))
        self.assertTrue(register(self.db, 'a', 'tv', 'tv', 2))
        self.assertTrue(remove_after_peer_revocation(self.db, 'a', 'tv'))
        self.assertTrue(register(self.db, 'a', 'tv2', 'tv', 2))
    def test_five_slots(self):
        for i in range(3):
            self.assertTrue(register(self.db, 'a', str(i), 'mobile', 5))
        self.assertFalse(register(self.db, 'a', '3', 'mobile', 5))
        self.assertTrue(register(self.db, 'a', '3', 'tv', 5))
        self.assertTrue(register(self.db, 'a', '4', 'tv', 5))
        self.assertFalse(register(self.db, 'a', '5', 'tv', 5))
        self.assertEqual(len(list_devices(self.db,'a')), 5)
        self.assertEqual(list_devices(self.db,'b'), [])
if __name__ == '__main__': unittest.main()

