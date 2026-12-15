INSERT INTO categories(name) VALUES ('IT'), ('Operations');
INSERT INTO cost_centers(category_id,name) SELECT id,'Infrastructure' FROM categories WHERE name='IT';
INSERT INTO cost_centers(category_id,name) SELECT id,'Warehouse' FROM categories WHERE name='Operations';
